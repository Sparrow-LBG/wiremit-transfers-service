package com.wayne.transfers;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TransferApiTest {

	// setUp restarts the identity sequences, so these ids are the same in every test.
	private static final long TENDAI = 1;
	private static final long TENDAIS_RECIPIENT = 1;
	private static final long RUDOS_RECIPIENT = 2;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbcClient;

	// Behaves like the real repository unless a test says otherwise.
	@MockitoSpyBean
	private TransferRepository repository;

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
	void createsAPendingTransferWithAThreePercentFee() throws Exception {
		String body = create(request(TENDAI, TENDAIS_RECIPIENT, "100.00"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/transfers/1"))
				.andExpect(jsonPath("$.id").value(1))
				.andExpect(jsonPath("$.customerId").value(1))
				.andExpect(jsonPath("$.recipientId").value(1))
				.andExpect(jsonPath("$.status").value("PENDING"))
				// Checked as text, because a JSON parser would not tell 3.00 from 3.0.
				.andExpect(content().string(containsString("\"amount\":100.00")))
				.andExpect(content().string(containsString("\"fee\":3.00")))
				.andExpect(content().string(containsString("\"total\":103.00")))
				.andReturn().getResponse().getContentAsString();

		String createdAt = JsonPath.read(body, "$.createdAt");
		assertThat(OffsetDateTime.parse(createdAt)).isNotNull();
		assertThat(jdbcClient.sql("SELECT total FROM transfers WHERE id = 1 AND status = 'PENDING'")
				.query(BigDecimal.class).single()).isEqualByComparingTo("103.00");
	}

	// 10.00 and 1000.00 are the limits themselves. 100.500 has only one decimal place that counts.
	@ParameterizedTest
	@CsvSource({
			"10.00,   10.00,   2.00,  12.00",
			"1000.00, 1000.00, 30.00, 1030.00",
			"100.500, 100.50,  3.02,  103.52" })
	void acceptsAmountsUpToAndIncludingTheLimits(String sent, String amount, String fee, String total)
			throws Exception {
		create(request(TENDAI, TENDAIS_RECIPIENT, sent))
				.andExpect(status().isCreated())
				.andExpect(content().string(containsString("\"amount\":" + amount)))
				.andExpect(content().string(containsString("\"fee\":" + fee)))
				.andExpect(content().string(containsString("\"total\":" + total)));

		assertThat(countTransfers()).isOne();
	}

	// The message is asserted too: the database would also answer some of these with a 400, so the
	// status alone would not show that the service checked them.
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsInvalidInputWithoutInsertingARow(String description, String body, String expectedMessage)
			throws Exception {
		create(body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.error").value("Bad Request"))
				.andExpect(jsonPath("$.message").value(containsString(expectedMessage)));

		assertThat(countTransfers()).isZero();
	}

	static Stream<Arguments> rejectsInvalidInputWithoutInsertingARow() {
		String range = "amount must be between 10.00 and 1000.00";
		String unreadable = "request body is missing, is not valid JSON, or has a value of the wrong type";
		return Stream.of(
				arguments("amount 9.99", request(1, 1, "9.99"), range),
				arguments("amount 1000.01", request(1, 1, "1000.01"), range),
				arguments("amount 100.001", request(1, 1, "100.001"), "amount must have at most 2 decimal places"),
				arguments("amount 0", request(1, 1, "0"), range),
				arguments("negative amount", request(1, 1, "-100.00"), range),
				arguments("missing amount", "{\"customerId\":1,\"recipientId\":1}", "amount is required"),
				arguments("missing customerId", "{\"recipientId\":1,\"amount\":100}", "customerId is required"),
				arguments("missing recipientId", "{\"customerId\":1,\"amount\":100}", "recipientId is required"),
				arguments("unknown customer", request(99, 1, "100.00"), "customer 99 not found"),
				arguments("unknown recipient", request(1, 99, "100.00"), "recipient 99 not found"),
				arguments("recipient of another customer", request(1, RUDOS_RECIPIENT, "100.00"),
						"recipient 2 does not belong to customer 1"),
				arguments("malformed JSON", "{\"customerId\":1,", unreadable),
				arguments("amount abc", request(1, 1, "\"abc\""), unreadable),
				arguments("fractional customerId", "{\"customerId\":1.9,\"recipientId\":1,\"amount\":100}", unreadable),
				arguments("empty body", "", unreadable));
	}

	@Test
	void namesEveryMissingField() throws Exception {
		create("{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message")
						.value("amount is required, customerId is required, recipientId is required"));
	}

	@Test
	void returnsAnExistingTransferWithTheSameBodyAsWhenItWasCreated() throws Exception {
		String created = create(request(TENDAI, TENDAIS_RECIPIENT, "100.00"))
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/transfers/1"))
				.andExpect(status().isOk())
				.andExpect(content().string(created));
	}

	@Test
	void answersNotFoundForAMissingTransfer() throws Exception {
		mockMvc.perform(get("/transfers/99"))
				.andExpect(status().isNotFound())
				.andExpect(content().json("""
						{"status":404,"error":"Not Found","message":"transfer 99 not found"}
						"""));
	}

	@Test
	void rejectsANonNumericIdInThePath() throws Exception {
		mockMvc.perform(get("/transfers/abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("id must be a number"));
	}

	// The catch-all handler for 500 must not swallow the statuses Spring MVC already gets right.
	@Test
	void keepsTheStatusOfAWrongMethodPathOrContentType() throws Exception {
		mockMvc.perform(get("/transfers"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.error").value("Method Not Allowed"));
		mockMvc.perform(get("/no-such-path"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("Not Found"));
		mockMvc.perform(post("/transfers").contentType(MediaType.TEXT_PLAIN).content("100"))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.error").value("Unsupported Media Type"));
	}

	// A client that does not accept JSON still gets the error as JSON, with the right status.
	@ParameterizedTest
	@CsvSource({
			"/transfers/999, 404, Not Found,   transfer 999 not found",
			"/transfers/abc, 400, Bad Request, id must be a number" })
	void answersErrorsAsJsonWhateverTheAcceptHeaderSays(String path, int code, String error, String message)
			throws Exception {
		mockMvc.perform(get(path).accept(MediaType.APPLICATION_XML))
				.andExpect(status().is(code))
				.andExpect(content().contentType(MediaType.APPLICATION_JSON))
				.andExpect(content().json("""
						{"status":%d,"error":"%s","message":"%s"}
						""".formatted(code, error, message), JsonCompareMode.STRICT));
	}

	// Stands in for a race: the checks pass, then the foreign key rejects the insert.
	@Test
	void answersAGenericBadRequestWhenTheDatabaseRejectsTheInsert() throws Exception {
		doReturn(true).when(repository).customerExists(99);
		doReturn(Optional.of(99L)).when(repository).findRecipientOwner(TENDAIS_RECIPIENT);

		create(request(99, TENDAIS_RECIPIENT, "100.00"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("transfer could not be created"));

		assertThat(countTransfers()).isZero();
	}

	@Test
	void hidesTheCauseOfAnUnexpectedError() throws Exception {
		doThrow(new IllegalStateException("secret detail")).when(repository).findById(1);

		mockMvc.perform(get("/transfers/1"))
				.andExpect(status().isInternalServerError())
				.andExpect(content().json("""
						{"status":500,"error":"Internal Server Error","message":"unexpected error"}
						""", JsonCompareMode.STRICT));
	}

	private ResultActions create(String body) throws Exception {
		return mockMvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static String request(long customerId, long recipientId, String amount) {
		return "{\"customerId\":%d,\"recipientId\":%d,\"amount\":%s}".formatted(customerId, recipientId, amount);
	}

	private long countTransfers() {
		return jdbcClient.sql("SELECT count(*) FROM transfers").query(Long.class).single();
	}

}
