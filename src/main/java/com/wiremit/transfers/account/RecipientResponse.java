package com.wiremit.transfers.account;

import com.wiremit.transfers.common.PhoneNumbers;
import com.wiremit.transfers.customer.Recipient;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * A recipient as clients see it. The payout number is masked here, on the server, so the full number
 * never reaches a browser after it was saved (not in responses, logs of responses, or browser caches).
 */
public record RecipientResponse(
        @Schema(example = "1") long id,
        @Schema(example = "Nyasha Moyo") String fullName,
        @Schema(example = "ZW") String countryCode,
        @Schema(description = "Last 4 digits only", example = "•••• 0011") String maskedPhone,
        @Schema(example = "2026-12-08T09:15:02Z") Instant createdAt,
        @Schema(example = "2026-12-08T09:15:02Z") Instant updatedAt) {

    public static RecipientResponse from(Recipient r) {
        return new RecipientResponse(r.id(), r.fullName(), r.countryCode(), PhoneNumbers.mask(r.phone()),
                r.createdAt(), r.updatedAt());
    }
}
