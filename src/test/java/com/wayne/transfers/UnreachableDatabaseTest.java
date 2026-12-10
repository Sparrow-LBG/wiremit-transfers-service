package com.wayne.transfers;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// No Testcontainers here: nothing listens on port 1. The pool settings override application.yaml,
// and -1 lets the application start without a database.
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:postgresql://localhost:1/x",
		"spring.datasource.hikari.connection-timeout=1000",
		"spring.datasource.hikari.initialization-fail-timeout=-1" })
@AutoConfigureMockMvc
class UnreachableDatabaseTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void healthAnswers503WithinTenSecondsWhenNoDatabaseIsListening() throws Exception {
		long start = System.nanoTime();

		mockMvc.perform(get("/health"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().json("""
						{"status":503,"error":"Service Unavailable",
						 "message":"service temporarily unavailable: database is not reachable"}
						""", JsonCompareMode.STRICT));

		assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
	}

}
