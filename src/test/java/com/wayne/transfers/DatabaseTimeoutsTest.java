package com.wayne.transfers;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Checks that the settings in application.yaml reach the pool, the driver and JdbcClient.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DatabaseTimeoutsTest {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcClient jdbcClient;

	@Test
	void thePoolWaitsThreeSecondsForAConnection() {
		assertThat(((HikariDataSource) dataSource).getConnectionTimeout()).isEqualTo(3000);
	}

	// The driver does not report its connect timeout, so this checks what the pool hands to it.
	@Test
	void theDriverIsGivenAThreeSecondConnectTimeout() {
		assertThat(((HikariDataSource) dataSource).getDataSourceProperties())
				.containsEntry("connectTimeout", "3");
	}

	// Asked of an open connection, so this is the value the driver applied, in milliseconds.
	@Test
	void connectionsHaveATenSecondSocketTimeout() throws SQLException {
		try (Connection connection = dataSource.getConnection()) {
			assertThat(connection.getNetworkTimeout()).isEqualTo(10_000);
		}
	}

	@Test
	void aQueryThroughJdbcClientIsCancelledAfterFiveSeconds() {
		long start = System.nanoTime();

		assertThatThrownBy(() -> jdbcClient.sql("SELECT pg_sleep(8)").query((rs, row) -> row).single())
				.isInstanceOf(QueryTimeoutException.class);

		assertThat(Duration.ofNanos(System.nanoTime() - start))
				.isBetween(Duration.ofSeconds(4), Duration.ofSeconds(8));
	}

}
