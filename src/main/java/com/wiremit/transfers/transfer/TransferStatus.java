package com.wiremit.transfers.transfer;

/** Mirrors the CHECK constraint on transfers.status. */
public enum TransferStatus {
    PENDING, PAID, FAILED, CANCELLED
}
