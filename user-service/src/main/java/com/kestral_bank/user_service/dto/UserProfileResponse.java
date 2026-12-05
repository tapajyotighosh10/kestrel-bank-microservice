package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.KycStatus;

import java.time.Instant;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        KycStatus kycStatus,
        boolean twoFaEnabled,
        Instant createdAt
) {
}
