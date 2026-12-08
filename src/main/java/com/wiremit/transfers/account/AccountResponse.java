package com.wiremit.transfers.account;

import com.wiremit.transfers.customer.Customer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** The signed-in customer's own details. Never includes the password hash. */
public record AccountResponse(
        @Schema(example = "17") long id,
        @Schema(example = "Tendai Moyo") String fullName,
        @Schema(example = "tendai@example.com") String email,
        @Schema(example = "+263771234567") String phone,
        @Schema(example = "2026-12-08T09:15:02Z") Instant createdAt) {

    public static AccountResponse from(Customer c) {
        return new AccountResponse(c.id(), c.fullName(), c.email(), c.phone(), c.createdAt());
    }
}
