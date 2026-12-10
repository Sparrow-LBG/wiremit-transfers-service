package com.wayne.transfers.service;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wayne.transfers.config.TransferRules;

class FeeCalculatorTest {

	// The minimum is written as "2", without decimals, so that the calculator has to set the scale.
	private final FeeCalculator calculator = calculatorWith("0.03", "2");

	@ParameterizedTest
	@CsvSource({
			"10.00,   2.00",
			"50.00,   2.00",
			"66.67,   2.00",
			"100.00,  3.00",
			"1000.00, 30.00" })
	void chargesTheFeesGivenInTheBrief(BigDecimal amount, BigDecimal expectedFee) {
		assertThat(calculator.calculate(amount)).isEqualByComparingTo(expectedFee);
	}

	// 3% of these is 2.265 and 2.505. HALF_EVEN would give 2.26 and 2.50.
	@ParameterizedTest
	@CsvSource({
			"75.50, 2.27",
			"83.50, 2.51" })
	void roundsHalfACentUp(BigDecimal amount, BigDecimal expectedFee) {
		assertThat(calculator.calculate(amount)).isEqualByComparingTo(expectedFee);
	}

	// 3% of these is 1.98, 1.995, 2.0001 and 2.4999. Only 1.98 needs the minimum: 1.995 already rounds to 2.00.
	@ParameterizedTest
	@CsvSource({
			"66.00, 2.00",
			"66.50, 2.00",
			"66.67, 2.00",
			"83.33, 2.50" })
	void appliesTheMinimumOnlyBelowIt(BigDecimal amount, BigDecimal expectedFee) {
		assertThat(calculator.calculate(amount)).isEqualByComparingTo(expectedFee);
	}

	@ParameterizedTest
	@CsvSource({
			"10.00,   2.00",
			"100.00,  3.00",
			"1000.00, 30.00" })
	void alwaysReturnsTwoDecimalPlaces(BigDecimal amount, String expectedFee) {
		assertThat(calculator.calculate(amount).toPlainString()).isEqualTo(expectedFee);
	}

	@Test
	void usesTheConfiguredRateAndMinimum() {
		FeeCalculator fivePercent = calculatorWith("0.05", "1.00");

		assertThat(fivePercent.calculate(new BigDecimal("100.00"))).isEqualByComparingTo("5.00");
		assertThat(fivePercent.calculate(new BigDecimal("10.00"))).isEqualByComparingTo("1.00");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "0", "0.00", "-0.01", "-100.00" })
	void rejectsAMissingOrNonPositiveAmount(BigDecimal amount) {
		assertThatThrownBy(() -> calculator.calculate(amount)).isInstanceOf(IllegalArgumentException.class);
	}

	// The calculator does not read the amount limits, so they are left out.
	private static FeeCalculator calculatorWith(String feeRate, String minFee) {
		return new FeeCalculator(new TransferRules(new BigDecimal(feeRate), new BigDecimal(minFee), null, null));
	}

}
