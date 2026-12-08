package com.wiremit.transfers.common;

/** The request clashes with existing data, e.g. an email that is already registered. Mapped to 409. */
public class ConflictException extends RuntimeException {

    private final String field;

    public ConflictException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
