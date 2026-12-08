package com.wiremit.transfers.transfer;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Body of POST /transfers. Shape checks only; facts that need the database live in TransferService. */
public record CreateTransferRequest(

        @NotNull(message = "customerId is required")
        @Positive(message = "customerId must be a positive number")
        Long customerId,

        @NotNull(message = "recipientId is required")
        @Positive(message = "recipientId must be a positive number")
        Long recipientId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "10.00", message = "amount must be between 10.00 and 1000.00 USD")
        @DecimalMax(value = "1000.00", message = "amount must be between 10.00 and 1000.00 USD")
        @Digits(integer = 4, fraction = 2, message = "amount must have at most 2 decimal places")
        BigDecimal amount) {
}
