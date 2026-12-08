package com.wiremit.transfers.common;

/** Only PENDING transfers can be cancelled. Mapped to 409. */
public class TransferNotCancellableException extends RuntimeException {

    public TransferNotCancellableException(long id, String status) {
        super("Transfer " + id + " is " + status + " and cannot be cancelled");
    }
}
