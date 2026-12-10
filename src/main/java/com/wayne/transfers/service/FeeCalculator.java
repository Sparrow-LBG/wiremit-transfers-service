package com.wayne.transfers.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.wayne.transfers.config.TransferRules;

@Component
public class FeeCalculator {

	private final TransferRules rules;

	public FeeCalculator(TransferRules rules) {
		this.rules = rules;
	}

	// The amount limits are not checked here; that is the service's job.
	public BigDecimal calculate(BigDecimal amount) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("amount must be positive");
		}
		BigDecimal fee = amount.multiply(rules.feeRate()).setScale(2, RoundingMode.HALF_UP);
		if (fee.compareTo(rules.minFee()) < 0) {
			// The configured minimum may have any number of decimals, so give it scale 2 too.
			return rules.minFee().setScale(2, RoundingMode.HALF_UP);
		}
		return fee;
	}

}
