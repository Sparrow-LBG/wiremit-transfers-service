package com.wayne.transfers.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// The money columns are NUMERIC(12,2), so values read from the database already have scale 2.
public record Transfer(
		Long id,
		Long customerId,
		Long recipientId,
		BigDecimal amount,
		BigDecimal fee,
		BigDecimal total,
		TransferStatus status,
		OffsetDateTime createdAt) {
}
