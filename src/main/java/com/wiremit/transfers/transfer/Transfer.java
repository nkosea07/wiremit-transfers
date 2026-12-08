package com.wiremit.transfers.transfer;

import java.math.BigDecimal;
import java.time.Instant;

/** One row of the transfers table. */
public record Transfer(
        long id,
        long customerId,
        long recipientId,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        TransferStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
