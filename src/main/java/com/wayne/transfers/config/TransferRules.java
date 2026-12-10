package com.wayne.transfers.config;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// @Validated makes the application fail at startup when a rule is missing or not positive.
@Validated
@ConfigurationProperties("transfers")
public record TransferRules(
		@NotNull @Positive BigDecimal feeRate,
		@NotNull @Positive BigDecimal minFee,
		@NotNull @Positive BigDecimal minAmount,
		@NotNull @Positive BigDecimal maxAmount) {
}
