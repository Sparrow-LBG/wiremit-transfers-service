package com.wayne.transfers.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.wayne.transfers.exception.ApiExceptionHandler;

@RestController
public class HealthController {

	record Health(String status) {
	}

	private final JdbcClient jdbcClient;

	public HealthController(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	// Failures are not caught here: ApiExceptionHandler turns them into 503.
	@Operation(summary = "Check that the service can reach its database")
	@ApiResponse(responseCode = "200", description = "The database answered")
	@ApiResponse(responseCode = "503", description = "The database is not reachable",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@GetMapping("/health")
	public Health health() {
		jdbcClient.sql("SELECT 1").query(Integer.class).single();
		return new Health("ok");
	}

}
