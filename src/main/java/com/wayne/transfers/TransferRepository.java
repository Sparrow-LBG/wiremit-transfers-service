package com.wayne.transfers;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
