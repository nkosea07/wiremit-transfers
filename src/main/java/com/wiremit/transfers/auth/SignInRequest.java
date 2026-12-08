package com.wiremit.transfers.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/** Body of POST /auth/login. */
public record SignInRequest(

        @Schema(example = "tendai@example.com")
        @NotBlank(message = "Enter your email address")
        @Size(max = 254, message = "Email must be 254 characters or fewer")
        String email,

        @NotBlank(message = "Enter your password")
        @Size(max = 128, message = "Password must be 128 characters or fewer")
        String password) {

    public SignInRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
