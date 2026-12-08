package com.wiremit.transfers.customer;

import io.swagger.v3.oas.annotations.media.Schema;

public record RecipientSummary(
        @Schema(example = "1") long id,
        @Schema(example = "Nyasha Moyo") String fullName,
        @Schema(description = "ISO 3166-1 alpha-2", example = "ZW") String countryCode) {
}
