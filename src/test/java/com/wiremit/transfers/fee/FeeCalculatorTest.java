package com.wiremit.transfers.fee;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeeCalculatorTest {

    @ParameterizedTest(name = "fee for {0} is {1}")
    @CsvSource({
            // the five cases from the brief
            "10.00,   2.00",   // 0.30 -> minimum applies
            "50.00,   2.00",   // 1.50 -> minimum applies
            "66.67,   2.00",   // 2.0001 rounds down to 2.00
            "100.00,  3.00",   // exact 3%
            "1000.00, 30.00",  // upper limit
            // extra edge cases
            "66.84,   2.01",   // 2.0052: first cent above the minimum
            "500.50,  15.02",  // 15.015: HALF_UP, not banker's rounding
            "333.33,  10.00",  // 9.9999 rounds up
    })
    void calculatesFee(String amount, String expectedFee) {
        BigDecimal fee = FeeCalculator.calculateFee(new BigDecimal(amount));

        assertThat(fee).isEqualByComparingTo(expectedFee);
        assertThat(fee.scale()).isEqualTo(2);
    }

    @Test
    void rejectsNullAmount() {
        assertThatThrownBy(() -> FeeCalculator.calculateFee(null))
                .isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-5.00"})
    void rejectsZeroOrNegativeAmount(String amount) {
        assertThatThrownBy(() -> FeeCalculator.calculateFee(new BigDecimal(amount)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
