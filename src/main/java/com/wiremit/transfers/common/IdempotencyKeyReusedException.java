package com.wiremit.transfers.common;

/** The same Idempotency-Key arrived with a different request body. Mapped to 422. */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException() {
        super("Idempotency-Key was already used with a different request");
    }
}
