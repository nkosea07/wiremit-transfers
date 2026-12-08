package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.InvalidTransferException;

import java.util.Locale;

/** Mirrors the CHECK constraint on transfers.status. */
public enum TransferStatus {
    PENDING, PAID, FAILED, CANCELLED;

    /** Parses the optional ?status= filter, case-insensitively. Null or blank means "no filter". */
    static TransferStatus fromFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidTransferException("status",
                    "status must be one of PENDING, PAID, FAILED, CANCELLED");
        }
    }
}
