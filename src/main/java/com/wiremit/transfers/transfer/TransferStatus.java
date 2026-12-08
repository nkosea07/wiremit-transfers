package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.InvalidTransferException;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Mirrors the CHECK constraint on transfers.status, and is the single place that says which status
 * changes are allowed:
 * <pre>
 *   PENDING -> PAID | FAILED | CANCELLED
 *   PAID, FAILED, CANCELLED are terminal
 * </pre>
 * Every status change goes through TransferRepository.transition, which builds its WHERE clause from here.
 */
public enum TransferStatus {
    PENDING, PAID, FAILED, CANCELLED;

    public boolean canTransitionTo(TransferStatus next) {
        return switch (this) {
            case PENDING -> next == PAID || next == FAILED || next == CANCELLED;
            case PAID, FAILED, CANCELLED -> false; // terminal: money has moved, or the transfer is over
        };
    }

    /** The statuses a transfer may be in for a move to {@code next} to be allowed, e.g. CANCELLED -> [PENDING]. */
    static List<TransferStatus> allowedSourcesOf(TransferStatus next) {
        return Arrays.stream(values()).filter(status -> status.canTransitionTo(next)).toList();
    }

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
