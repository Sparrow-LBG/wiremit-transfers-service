package com.wayne.transfers.exception;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.util.ClassUtils;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

// Errors raised inside Spring MVC use the {status, error, message} JSON shape. A few container-level cases
// (TRACE requests and malformed URL encoding such as /transfers/%2F) are answered by Spring Boot or Tomcat
// before the application and use their own formats. The base class already knows the right status for
// Spring MVC's own exceptions (404, 405, 415 and so on), which a plain catch-all would turn into 500.
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	public record ApiError(int status, String error, String message) {
	}

	@ExceptionHandler(BadRequestException.class)
	ResponseEntity<Object> handleBadRequest(BadRequestException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	@ExceptionHandler(NotFoundException.class)
	ResponseEntity<Object> handleNotFound(NotFoundException ex) {
		return error(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(ConflictException.class)
	ResponseEntity<Object> handleConflict(ConflictException ex) {
		return error(HttpStatus.CONFLICT, ex.getMessage());
	}

	// The exception text can name the host and user, so it is only logged.
	@ExceptionHandler({ CannotGetJdbcConnectionException.class, DataAccessResourceFailureException.class,
			QueryTimeoutException.class })
	ResponseEntity<Object> handleDatabaseUnavailable(Exception ex) {
		log.warn("Database unavailable", ex);
		return error(HttpStatus.SERVICE_UNAVAILABLE, "service temporarily unavailable: database is not reachable");
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception ex) {
		log.error("Unexpected error", ex);
		return error(HttpStatus.INTERNAL_SERVER_ERROR, "unexpected error");
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		// Each message starts with its field name. Sorted, because the order of the errors is not fixed.
		String message = ex.getBindingResult().getFieldErrors().stream()
				.map(fieldError -> fieldError.getDefaultMessage())
				.sorted()
				.collect(Collectors.joining(", "));
		return error(HttpStatus.BAD_REQUEST, message);
	}

	// The exception text describes parser internals, so it is not passed on.
	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return error(HttpStatus.BAD_REQUEST,
				"request body is missing, is not valid JSON, or has a value of the wrong type");
	}

	@Override
	protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		Class<?> type = ex.getRequiredType();
		// A long path variable reports the primitive type, which is not a subclass of Number until wrapped.
		boolean isNumber = type != null && Number.class.isAssignableFrom(ClassUtils.resolvePrimitiveIfNecessary(type));
		return error(HttpStatus.BAD_REQUEST, isNumber
				? ex.getPropertyName() + " must be a number"
				: "parameter '" + ex.getPropertyName() + "' has an invalid value");
	}

	// All the other Spring MVC exceptions end up here.
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		HttpStatus status = HttpStatus.valueOf(statusCode.value());
		String message = status.getReasonPhrase();
		if (status.is5xxServerError()) {
			log.error("Unexpected error", ex);
			message = "unexpected error";
		}
		else if (ex instanceof ErrorResponse errorResponse) {
			message = errorResponse.getBody().getDetail();
		}
		// The headers matter: a 405 response lists the allowed methods in them.
		return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON)
				.body(new ApiError(status.value(), status.getReasonPhrase(), message));
	}

	private static ResponseEntity<Object> error(HttpStatus status, String message) {
		// A set content type skips the Accept header; without it the error could not be written for XML clients.
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
				.body(new ApiError(status.value(), status.getReasonPhrase(), message));
	}

}
