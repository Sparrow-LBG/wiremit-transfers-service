package com.wayne.transfers.controller;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.wayne.transfers.dto.CreateTransferRequest;
import com.wayne.transfers.exception.ApiExceptionHandler;
import com.wayne.transfers.model.Transfer;
import com.wayne.transfers.service.TransferService;

@RestController
public class TransferController {

	private final TransferService service;

	public TransferController(TransferService service) {
		this.service = service;
	}

	@Operation(summary = "Create a pending transfer")
	@ApiResponse(responseCode = "201", description = "Created")
	@ApiResponse(responseCode = "400", description = "Invalid input, or unknown customer or recipient",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "415", description = "The body is not sent as JSON",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "503", description = "The database is not reachable",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@PostMapping("/transfers")
	public ResponseEntity<Transfer> create(@Valid @RequestBody CreateTransferRequest request) {
		Transfer transfer = service.create(request);
		return ResponseEntity.created(URI.create("/transfers/" + transfer.id())).body(transfer);
	}

	@Operation(summary = "Fetch a transfer")
	@ApiResponse(responseCode = "200", description = "The transfer")
	@ApiResponse(responseCode = "400", description = "The id is not a number",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "404", description = "No such transfer",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "503", description = "The database is not reachable",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@GetMapping("/transfers/{id}")
	public Transfer findById(@PathVariable("id") long id) {
		return service.findById(id);
	}

	@Operation(summary = "Cancel a pending transfer")
	@ApiResponse(responseCode = "200", description = "The cancelled transfer")
	@ApiResponse(responseCode = "400", description = "The id is not a number",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "404", description = "No such transfer",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "409", description = "The transfer is not pending",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "503", description = "The database is not reachable",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@PatchMapping("/transfers/{id}/cancel")
	public Transfer cancel(@PathVariable("id") long id) {
		return service.cancel(id);
	}

	// status is a String so that the service can answer a bad value with the list of allowed ones.
	@Operation(summary = "List a customer's transfers, newest first")
	@ApiResponse(responseCode = "200", description = "The transfers, possibly none")
	@ApiResponse(responseCode = "400", description = "Bad status, or the id is not a number",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "404", description = "No such customer",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@ApiResponse(responseCode = "503", description = "The database is not reachable",
			content = @Content(schema = @Schema(implementation = ApiExceptionHandler.ApiError.class)))
	@GetMapping("/customers/{id}/transfers")
	public List<Transfer> findByCustomer(@PathVariable("id") long customerId,
			@RequestParam(name = "status", required = false) String status) {
		return service.findByCustomer(customerId, status);
	}

}
