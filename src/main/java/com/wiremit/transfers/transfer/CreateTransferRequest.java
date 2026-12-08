package com.wiremit.transfers.transfer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Body of POST /transfers. Shape checks only; facts that need the database live in TransferService. */
public record CreateTransferRequest(

        @Schema(description = "The sending customer", example = "1")
        @NotNull(message = "customerId is required")
        @Positive(message = "customerId must be a positive number")
        Long customerId,

        @Schema(description = "One of the customer's saved recipients", example = "1")
        @NotNull(message = "recipientId is required")
        @Positive(message = "recipientId must be a positive number")
        Long recipientId,

        @Schema(description = "USD, 10.00 to 1000.00 inclusive, at most 2 decimals", example = "100.00")
        @NotNull(message = "amount is required")
        @DecimalMin(value = "10.00", message = "amount must be between 10.00 and 1000.00 USD")
        @DecimalMax(value = "1000.00", message = "amount must be between 10.00 and 1000.00 USD")
        @Digits(integer = 4, fraction = 2, message = "amount must have at most 2 decimal places")
        BigDecimal amount) {
}
