package com.wiremit.transfers.common;

/** Input that is well-formed but breaks a rule. Mapped to 400, with the message shown against {@code field}. */
public class InvalidInputException extends RuntimeException {

    private final String field;

    public InvalidInputException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
