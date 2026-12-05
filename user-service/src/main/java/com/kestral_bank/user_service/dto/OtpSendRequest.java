package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.OtpPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OtpSendRequest(
        @NotBlank(message = "Target email or phone is required")
        String target,

        @NotNull(message = "OTP purpose is required")
        OtpPurpose purpose
) {
}
