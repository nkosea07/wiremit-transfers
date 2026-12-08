package com.wiremit.transfers.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Wiremit fee rule: 3% of the amount, rounded HALF_UP to cents, never below USD 2.00.
 * <p>
 * The 10.00-1000.00 amount limit is deliberately not checked here: that is a transfer rule,
 * enforced by request validation and the database.
 */
public final class FeeCalculator {

    static final BigDecimal RATE    = new BigDecimal("0.03");
    static final BigDecimal MIN_FEE = new BigDecimal("2.00");

    private FeeCalculator() {}

    public static BigDecimal calculateFee(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        BigDecimal fee = amount.multiply(RATE).setScale(2, RoundingMode.HALF_UP);
        return fee.max(MIN_FEE);
    }
}
