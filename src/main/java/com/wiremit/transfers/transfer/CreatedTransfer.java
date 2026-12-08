package com.wiremit.transfers.transfer;

/** Result of POST /transfers. replayed = true when an Idempotency-Key matched an earlier request. */
public record CreatedTransfer(Transfer transfer, boolean replayed) {
}
