package com.wiremit.transfers.auth;

import org.springframework.security.core.AuthenticatedPrincipal;

import java.io.Serializable;

/**
 * Who is signed in to a session: just the customer id. Kept in the server-side session (never in the
 * cookie). getName() is what Spring Session indexes, so all of a customer's sessions can be found by id.
 */
public record SessionCustomer(long id) implements AuthenticatedPrincipal, Serializable {

    @Override
    public String getName() {
        return String.valueOf(id);
    }
}
