package com.wayne.transfers.model;

// Mirrors the transfers_status_valid CHECK in sql/schema.sql.
public enum TransferStatus {
	PENDING,
	PAID,
	FAILED,
	CANCELLED
}
