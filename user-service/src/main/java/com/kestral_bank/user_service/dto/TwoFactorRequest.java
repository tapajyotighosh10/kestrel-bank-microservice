package com.kestral_bank.user_service.dto;

import jakarta.validation.constraints.NotNull;

public record TwoFactorRequest(
        @NotNull(message = "Enabled flag is required")
        Boolean enabled
) {
}
