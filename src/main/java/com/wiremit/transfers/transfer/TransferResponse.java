package com.wiremit.transfers.transfer;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/** What the API returns for a transfer. Single-currency v1, so currency is a constant. */
public record TransferResponse(
        @Schema(example = "13") long id,
        @Schema(example = "1") long customerId,
        @Schema(example = "1") long recipientId,
        @Schema(description = "USD, 2 decimals", example = "100.00") BigDecimal amount,
        @Schema(description = "3% of amount, rounded half-up, minimum 2.00", example = "3.00") BigDecimal fee,
        @Schema(description = "amount + fee: what the customer pays", example = "103.00") BigDecimal total,
        @Schema(example = "USD") String currency,
        @Schema(example = "PENDING") TransferStatus status,
        @Schema(description = "ISO-8601, UTC", example = "2026-12-08T09:15:02Z") Instant createdAt) {

    static final String CURRENCY = "USD";

    static TransferResponse from(Transfer t) {
        return new TransferResponse(t.id(), t.customerId(), t.recipientId(),
                t.amount(), t.fee(), t.total(), CURRENCY, t.status(), t.createdAt());
    }
}
