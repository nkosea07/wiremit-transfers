package com.wiremit.transfers.transfer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Body of POST /account/transfers. The same limits as CreateTransferRequest, but the customer comes from the
 * session, and the messages are written for customers (they are shown in the web UI).
 */
public record AccountTransferRequest(

        @Schema(description = "One of your saved recipients", example = "1")
        @NotNull(message = "Choose a recipient")
        @Positive(message = "Choose a recipient")
        Long recipientId,

        @Schema(description = "USD, 10.00 to 1000.00 inclusive, at most 2 decimals", example = "100.00")
        @NotNull(message = "Enter an amount")
        @DecimalMin(value = "10.00", message = "Enter an amount from 10.00 to 1,000.00 USD")
        @DecimalMax(value = "1000.00", message = "Enter an amount from 10.00 to 1,000.00 USD")
        @Digits(integer = 4, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal amount) {
}
