package com.wiremit.transfers.auth;

import com.wiremit.transfers.common.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/** Body of POST /auth/register. Values are tidied (trimmed, email lower-cased) before they are validated. */
public record RegisterRequest(

        @Schema(example = "Tendai Moyo")
        @NotBlank(message = "Enter your full name")
        @Size(max = 120, message = "Full name must be 120 characters or fewer")
        String fullName,

        @Schema(example = "tendai@example.com")
        @NotBlank(message = "Enter your email address")
        @Email(message = "Enter a valid email address")
        @Size(max = 254, message = "Email must be 254 characters or fewer")
        String email,

        @Schema(description = "Optional, international format", example = "+263771234567")
        @Pattern(regexp = PhoneNumbers.E164, message = PhoneNumbers.E164_MESSAGE)
        String phone,

        @Schema(description = "12 to 128 characters", example = "correct-horse-battery")
        @NotNull(message = "Choose a password")
        @Size(min = 12, max = 128, message = "Use 12 to 128 characters")
        String password) {

    public RegisterRequest {
        fullName = fullName == null ? null : fullName.trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        phone = PhoneNumbers.normalize(phone);
        // password is used exactly as typed
    }
}
