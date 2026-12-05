package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.IncomeBracket;
import com.kestral_bank.user_service.entity.KycStatus;
import com.kestral_bank.user_service.entity.OccupationType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String customerId,
        String fullName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String panMasked,
        String city,
        String state,
        OccupationType occupation,
        IncomeBracket incomeBracket,
        KycStatus kycStatus,
        boolean emailVerified,
        boolean phoneVerified,
        boolean twoFaEnabled,
        Instant createdAt
) {
}
