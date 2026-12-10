package com.wayne.transfers;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransferController {

	private final TransferService service;

	public TransferController(TransferService service) {
		this.service = service;
	}

	@PostMapping("/transfers")
	public ResponseEntity<Transfer> create(@Valid @RequestBody CreateTransferRequest request) {
		Transfer transfer = service.create(request);
		return ResponseEntity.created(URI.create("/transfers/" + transfer.id())).body(transfer);
	}

	@GetMapping("/transfers/{id}")
	public Transfer findById(@PathVariable("id") long id) {
		return service.findById(id);
	}

	@PatchMapping("/transfers/{id}/cancel")
	public Transfer cancel(@PathVariable("id") long id) {
		return service.cancel(id);
	}

	// status is a String so that the service can answer a bad value with the list of allowed ones.
	@GetMapping("/customers/{id}/transfers")
	public List<Transfer> findByCustomer(@PathVariable("id") long customerId,
			@RequestParam(name = "status", required = false) String status) {
		return service.findByCustomer(customerId, status);
	}

}
