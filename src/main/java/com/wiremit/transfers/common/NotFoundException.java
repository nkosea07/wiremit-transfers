package com.wiremit.transfers.common;

/** The resource named in the URL path does not exist. Mapped to 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
