package com.wiremit.transfers.transfer;

import java.math.BigDecimal;
import java.time.Instant;

/** What the API returns for a transfer. Single-currency v1, so currency is a constant. */
public record TransferResponse(
        long id,
        long customerId,
        long recipientId,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        String currency,
        TransferStatus status,
        Instant createdAt) {

    static final String CURRENCY = "USD";

    static TransferResponse from(Transfer t) {
        return new TransferResponse(t.id(), t.customerId(), t.recipientId(),
                t.amount(), t.fee(), t.total(), CURRENCY, t.status(), t.createdAt());
    }
}
