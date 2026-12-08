package com.wiremit.transfers.customer;

import java.time.Instant;

/** One saved recipient. phone is the payout number: it is only ever sent to clients masked. */
public record Recipient(long id, long customerId, String fullName, String countryCode, String phone,
                        Instant createdAt, Instant updatedAt) {
}
