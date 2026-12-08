package com.wiremit.transfers.common;

/** Input that is well-formed but breaks a business rule. Mapped to 400 against {@code field}. */
public class InvalidTransferException extends RuntimeException {

    private final String field;

    public InvalidTransferException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
