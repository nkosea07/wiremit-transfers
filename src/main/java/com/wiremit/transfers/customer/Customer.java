package com.wiremit.transfers.customer;

import java.time.Instant;

/** One row of the customers table, without the password hash (that never leaves CustomerRepository's callers). */
public record Customer(long id, String fullName, String email, String phone, Instant createdAt, Instant updatedAt) {
}
