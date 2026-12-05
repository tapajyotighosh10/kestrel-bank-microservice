package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.KycStatus;

import java.util.UUID;

public record KycStatusResponse(
        UUID userId,
        KycStatus kycStatus,
        String documentKey
) {
}
