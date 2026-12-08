package com.wiremit.transfers.account;

import com.wiremit.transfers.common.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;
import java.util.Set;

/**
 * Request bodies for /account/recipients. Only what a payout needs: who, which country, which number.
 * Values are tidied (trimmed, country upper-cased, spaces removed from numbers) before validation.
 */
public final class RecipientRequests {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

    private RecipientRequests() {}

    static boolean isCountry(String code) {
        return code != null && ISO_COUNTRIES.contains(code);
    }

    /** POST /account/recipients */
    public record Create(
            @Schema(example = "Nyasha Moyo")
            @NotBlank(message = "Enter the recipient's full name")
            @Size(max = 120, message = "Full name must be 120 characters or fewer")
            String fullName,

            @Schema(description = "ISO 3166-1 alpha-2", example = "ZW")
            @NotBlank(message = "Choose a country")
            @Pattern(regexp = "[A-Z]{2}", message = "Choose a country")
            String countryCode,

            @Schema(description = "Mobile wallet number for the payout, international format", example = "+263774000011")
            @NotBlank(message = "Enter the recipient's mobile number")
            @Pattern(regexp = PhoneNumbers.E164, message = PhoneNumbers.E164_MESSAGE)
            String phone) {

        public Create {
            fullName = fullName == null ? null : fullName.trim();
            countryCode = countryCode == null ? null : countryCode.trim().toUpperCase(Locale.ROOT);
            phone = PhoneNumbers.normalize(phone);
        }
    }

    /** PUT /account/recipients/{id}. Leave phone out (or empty) to keep the saved number. */
    public record Update(
            @Schema(example = "Nyasha Moyo")
            @NotBlank(message = "Enter the recipient's full name")
            @Size(max = 120, message = "Full name must be 120 characters or fewer")
            String fullName,

            @Schema(description = "ISO 3166-1 alpha-2", example = "ZW")
            @NotBlank(message = "Choose a country")
            @Pattern(regexp = "[A-Z]{2}", message = "Choose a country")
            String countryCode,

            @Schema(description = "Optional: a new mobile number. Omit to keep the saved one.", example = "+263774000011")
            @Pattern(regexp = PhoneNumbers.E164, message = PhoneNumbers.E164_MESSAGE)
            String phone) {

        public Update {
            fullName = fullName == null ? null : fullName.trim();
            countryCode = countryCode == null ? null : countryCode.trim().toUpperCase(Locale.ROOT);
            phone = PhoneNumbers.normalize(phone);
        }
    }
}
