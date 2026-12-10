package com.wayne.transfers;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.wayne.transfers.repository.TransferRepository;

// The failures are faked, to check how each exception is mapped. UnreachableDatabaseTest uses a real one.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DatabaseOutageTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoSpyBean
	private TransferRepository repository;

	// /health does not go through the repository.
	@MockitoSpyBean
	private JdbcClient jdbcClient;

	// The messages carry the kind of detail that must not reach the client.
	static Stream<RuntimeException> outages() {
		String detail = "Connection to db.internal:5432 refused, user=transfers_app";
		return Stream.of(
				new CannotGetJdbcConnectionException(detail),
				new DataAccessResourceFailureException(detail),
				new QueryTimeoutException(detail));
	}

	@ParameterizedTest
	@MethodSource("outages")
	void everyTransferEndpointAnswers503WhenTheDatabaseFails(RuntimeException failure) throws Exception {
		// The first repository call of each endpoint.
		doThrow(failure).when(repository).findById(anyLong());
		doThrow(failure).when(repository).cancel(anyLong());
		doThrow(failure).when(repository).customerExists(anyLong());

		List<RequestBuilder> requests = List.of(
				get("/transfers/1"),
				post("/transfers").contentType(MediaType.APPLICATION_JSON)
						.content("{\"customerId\": 1, \"recipientId\": 1, \"amount\": 100}"),
				patch("/transfers/1/cancel"),
				get("/customers/1/transfers"));

		for (RequestBuilder request : requests) {
			expectServiceUnavailable(request);
		}
	}

	@ParameterizedTest
	@MethodSource("outages")
	void healthAnswers503WhenTheDatabaseFails(RuntimeException failure) throws Exception {
		doThrow(failure).when(jdbcClient).sql("SELECT 1");

		expectServiceUnavailable(get("/health"));
	}

	// Strict, so any extra field, such as a stack trace or the exception text, fails the test.
	private void expectServiceUnavailable(RequestBuilder request) throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().json("""
						{"status":503,"error":"Service Unavailable",
						 "message":"service temporarily unavailable: database is not reachable"}
						""", JsonCompareMode.STRICT));
	}

}
