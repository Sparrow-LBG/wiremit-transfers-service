package com.wayne.transfers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Inserts directly, without the API, to show the database rejects bad rows by itself.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SchemaConstraintsTest {

	// setUp restarts the identity sequences, so these ids are the same in every test.
	private static final long CUSTOMER = 1;
	private static final long OWN_RECIPIENT = 1;
	private static final long OTHER_CUSTOMERS_RECIPIENT = 2;

	@Autowired
	private JdbcClient jdbcClient;

	@BeforeEach
	void setUp() {
		jdbcClient.sql("TRUNCATE customers, recipients, transfers RESTART IDENTITY CASCADE").update();
		jdbcClient.sql("""
				INSERT INTO customers (full_name, email)
				VALUES ('Tendai Test', 'tendai@example.test'), ('Rudo Test', 'rudo@example.test')
				""").update();
		jdbcClient.sql("""
				INSERT INTO recipients (customer_id, full_name)
				VALUES (1, 'Recipient Of Tendai'), (2, 'Recipient Of Rudo')
				""").update();
	}

	@Test
	void acceptsAValidTransfer() {
		assertThat(insert(OWN_RECIPIENT, "100.00", "3.00", "103.00", "PENDING")).isOne();
	}

	// Each row breaks one rule only, and the constraint is named so that no other rule can pass the test.
	@ParameterizedTest
	@CsvSource({
			"9.99,    2.00,  11.99,   PENDING, transfers_amount_range",
			"1000.01, 30.00, 1030.01, PENDING, transfers_amount_range",
			"50.00,   1.99,  51.99,   PENDING, transfers_fee_minimum",
			"100.00,  3.00,  104.00,  PENDING, transfers_total_sum",
			"100.00,  3.00,  103.00,  DONE,    transfers_status_valid" })
	void rejectsARowThatBreaksARule(String amount, String fee, String total, String status, String constraint) {
		assertThatThrownBy(() -> insert(OWN_RECIPIENT, amount, fee, total, status))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(constraint);
	}

	@Test
	void rejectsARecipientOwnedByAnotherCustomer() {
		assertThatThrownBy(() -> insert(OTHER_CUSTOMERS_RECIPIENT, "100.00", "3.00", "103.00", "PENDING"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("transfers_recipient_owner_fk");
	}

	private int insert(long recipientId, String amount, String fee, String total, String status) {
		return jdbcClient.sql("""
				INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status)
				VALUES (:customerId, :recipientId, CAST(:amount AS numeric), CAST(:fee AS numeric),
				        CAST(:total AS numeric), :status)
				""")
				.param("customerId", CUSTOMER)
				.param("recipientId", recipientId)
				.param("amount", amount)
				.param("fee", fee)
				.param("total", total)
				.param("status", status)
				.update();
	}

}
