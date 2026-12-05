package com.kestral_bank.user_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TwoFactorVerifyRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Please enter a valid email address")
        String email,

        @NotBlank(message = "2FA code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "2FA code must be 6 digits")
        String otp
) {
}
