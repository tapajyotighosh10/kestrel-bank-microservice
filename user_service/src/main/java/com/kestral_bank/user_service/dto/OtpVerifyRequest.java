package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.OtpPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpVerifyRequest(
        @NotBlank(message = "Target email or phone is required")
        String target,

        @NotNull(message = "OTP purpose is required")
        OtpPurpose purpose,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit code")
        String otp
) {
}
