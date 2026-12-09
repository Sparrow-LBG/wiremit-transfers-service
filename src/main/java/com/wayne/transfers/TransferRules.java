package com.wayne.transfers;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("transfers")
public record TransferRules(BigDecimal feeRate, BigDecimal minFee, BigDecimal minAmount, BigDecimal maxAmount) {
}
