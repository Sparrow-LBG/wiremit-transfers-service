package com.wayne.transfers.repository;

import java.math.BigDecimal;
import java.sql.Types;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.wayne.transfers.model.Transfer;
import com.wayne.transfers.model.TransferStatus;

// query(Transfer.class) maps columns to the record by name: customer_id fills customerId.
@Repository
public class TransferRepository {

	private static final String COLUMNS = "id, customer_id, recipient_id, amount, fee, total, status, created_at";

	private final JdbcClient jdbcClient;

	public TransferRepository(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	// id and created_at come from the database, so RETURNING reads the row as stored.
	public Transfer insert(long customerId, long recipientId, BigDecimal amount, BigDecimal fee, BigDecimal total,
			TransferStatus status) {
		return jdbcClient.sql("""
				INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status)
				VALUES (:customerId, :recipientId, :amount, :fee, :total, :status)
				RETURNING %s
				""".formatted(COLUMNS))
				.param("customerId", customerId)
				.param("recipientId", recipientId)
				.param("amount", amount)
				.param("fee", fee)
				.param("total", total)
				.param("status", status.name())
				.query(Transfer.class)
				.single();
	}

	public Optional<Transfer> findById(long id) {
		return jdbcClient.sql("SELECT %s FROM transfers WHERE id = :id".formatted(COLUMNS))
				.param("id", id)
				.query(Transfer.class)
				.optional();
	}

	// One statement, so the status cannot change between checking it and writing it. Empty when no row matched.
	public Optional<Transfer> cancel(long id) {
		return jdbcClient.sql("""
				UPDATE transfers SET status = 'CANCELLED'
				WHERE id = :id AND status = 'PENDING'
				RETURNING %s
				""".formatted(COLUMNS))
				.param("id", id)
				.query(Transfer.class)
				.optional();
	}

	// A null status means all of them. The id breaks ties between equal timestamps.
	public List<Transfer> findByCustomer(long customerId, TransferStatus status) {
		return jdbcClient.sql("""
				SELECT %s FROM transfers
				WHERE customer_id = :customerId
				  AND (CAST(:status AS VARCHAR) IS NULL OR status = :status)
				ORDER BY created_at DESC, id DESC
				""".formatted(COLUMNS))
				.param("customerId", customerId)
				.param("status", status == null ? null : status.name(), Types.VARCHAR)
				.query(Transfer.class)
				.list();
	}

	public boolean customerExists(long id) {
		return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM customers WHERE id = :id)")
				.param("id", id)
				.query(Boolean.class)
				.single();
	}

	// Empty when there is no such recipient.
	public Optional<Long> findRecipientOwner(long recipientId) {
		return jdbcClient.sql("SELECT customer_id FROM recipients WHERE id = :id")
				.param("id", recipientId)
				.query(Long.class)
				.optional();
	}

}
