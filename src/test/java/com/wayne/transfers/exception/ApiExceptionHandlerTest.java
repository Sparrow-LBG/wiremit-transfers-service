package com.wayne.transfers.exception;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

// Calls the handler directly, because no endpoint takes a parameter that is not a number yet.
class ApiExceptionHandlerTest {

	@ParameterizedTest
	@CsvSource({
			"id,     long,                              id must be a number",
			"id,     java.lang.Long,                    id must be a number",
			"status, com.wayne.transfers.model.TransferStatus, parameter 'status' has an invalid value" })
	void saysANumberIsNeededOnlyWhenTheTypeIsANumber(String name, Class<?> requiredType, String message) {
		TypeMismatchException mismatch = new TypeMismatchException("abc", requiredType);
		mismatch.initPropertyName(name);

		ResponseEntity<Object> response = new ApiExceptionHandler()
				.handleTypeMismatch(mismatch, new HttpHeaders(), HttpStatus.BAD_REQUEST, null);

		assertThat(response.getBody()).isEqualTo(new ApiExceptionHandler.ApiError(400, "Bad Request", message));
	}

}
