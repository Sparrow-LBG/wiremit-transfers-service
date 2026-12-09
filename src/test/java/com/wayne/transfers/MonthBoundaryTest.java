package com.wayne.transfers;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

// 2026-12-31 22:30 UTC is already 00:30 on 1 January 2027 in Harare (UTC+2), so "this month"
// must be January there, although a UTC session still says December.
// @Transactional keeps each test on one connection, and SET LOCAL ends with the transaction.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class MonthBoundaryTest {

	private static final String HARARE_MONTH_START =
			"SELECT date_trunc('month', timestamptz '2026-12-31 22:30:00+00', 'Africa/Harare')";

	private static final String SESSION_MONTH_START =
			"SELECT date_trunc('month', timestamptz '2026-12-31 22:30:00+00')";

	@Autowired
	private JdbcClient jdbcClient;

	@Test
	void monthBoundaryUsesHarareTimeNotSessionTime() {
		useSessionTimeZone("UTC");

		assertThat(queryTimestamp(HARARE_MONTH_START).toInstant())
				.isEqualTo(OffsetDateTime.parse("2027-01-01T00:00:00+02:00").toInstant());
	}

	@Test
	void twoArgumentDateTruncInUtcSessionStillReportsDecember() {
		useSessionTimeZone("UTC");

		assertThat(queryTimestamp(SESSION_MONTH_START).toInstant())
				.isEqualTo(OffsetDateTime.parse("2026-12-01T00:00:00+00:00").toInstant());
	}

	@Test
	void harareMonthStartIsTheSameInUtcAndHarareSessions() {
		useSessionTimeZone("UTC");
		OffsetDateTime fromUtcSession = queryTimestamp(HARARE_MONTH_START);

		useSessionTimeZone("Africa/Harare");
		OffsetDateTime fromHarareSession = queryTimestamp(HARARE_MONTH_START);

		assertThat(fromHarareSession.toInstant()).isEqualTo(fromUtcSession.toInstant());
	}

	// SET does not accept bind parameters; the zone names are constants from this class.
	private void useSessionTimeZone(String zone) {
		jdbcClient.sql("SET LOCAL TIME ZONE '" + zone + "'").update();
	}

	private OffsetDateTime queryTimestamp(String sql) {
		return jdbcClient.sql(sql).query(OffsetDateTime.class).single();
	}

}
