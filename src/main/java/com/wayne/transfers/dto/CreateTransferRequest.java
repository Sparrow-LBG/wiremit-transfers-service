package com.wayne.transfers.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

// Only presence is checked here. The amount rules come from config, so the service checks them.
public record CreateTransferRequest(
		@NotNull(message = "customerId is required") Long customerId,
		@NotNull(message = "recipientId is required") Long recipientId,
		@NotNull(message = "amount is required") BigDecimal amount) {
}
