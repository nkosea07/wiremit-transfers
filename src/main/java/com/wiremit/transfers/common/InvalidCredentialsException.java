package com.wiremit.transfers.common;

/**
 * Sign-in failed. Mapped to 401. Deliberately one message for "no such email" and "wrong password",
 * so the response never reveals which emails have accounts.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Email or password is incorrect");
    }
}
