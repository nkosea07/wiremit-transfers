package com.wiremit.transfers.customer;

import io.swagger.v3.oas.annotations.media.Schema;

public record CustomerSummary(
        @Schema(example = "1") long id,
        @Schema(example = "Tendai Moyo") String fullName) {
}
