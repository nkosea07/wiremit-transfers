package com.wiremit.transfers.account;

import com.wiremit.transfers.common.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/** Request bodies for the /account endpoints. Values are tidied before they are validated. */
public final class AccountRequests {

    private AccountRequests() {}

    /** PUT /account */
    public record UpdateDetails(
            @Schema(example = "Tendai Moyo")
            @NotBlank(message = "Enter your full name")
            @Size(max = 120, message = "Full name must be 120 characters or fewer")
            String fullName,

            @Schema(description = "Optional, international format", example = "+263771234567")
            @Pattern(regexp = PhoneNumbers.E164, message = PhoneNumbers.E164_MESSAGE)
            String phone) {

        public UpdateDetails {
            fullName = fullName == null ? null : fullName.trim();
            phone = PhoneNumbers.normalize(phone);
        }
    }

    /** PUT /account/email: the email is how you sign in, so changing it needs your password. */
    public record ChangeEmail(
            @Schema(example = "tendai.new@example.com")
            @NotBlank(message = "Enter your email address")
            @Email(message = "Enter a valid email address")
            @Size(max = 254, message = "Email must be 254 characters or fewer")
            String email,

            @NotBlank(message = "Enter your current password")
            @Size(max = 128, message = "Password must be 128 characters or fewer")
            String currentPassword) {

        public ChangeEmail {
            email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        }
    }

    /** PUT /account/password */
    public record ChangePassword(
            @NotBlank(message = "Enter your current password")
            @Size(max = 128, message = "Password must be 128 characters or fewer")
            String currentPassword,

            @NotNull(message = "Choose a new password")
            @Size(min = 12, max = 128, message = "Use 12 to 128 characters")
            String newPassword) {
    }
}
