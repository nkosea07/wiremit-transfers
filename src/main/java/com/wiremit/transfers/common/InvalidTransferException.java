package com.wiremit.transfers.common;

/** Input that is well-formed but breaks a transfer rule. Mapped to 400 against {@code field}. */
public class InvalidTransferException extends InvalidInputException {

    public InvalidTransferException(String field, String message) {
        super(field, message);
    }
}
