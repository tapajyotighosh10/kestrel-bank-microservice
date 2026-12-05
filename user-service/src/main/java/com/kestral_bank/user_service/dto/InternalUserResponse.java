package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.KycStatus;

import java.util.UUID;

/**
 * Lightweight user summary exposed to internal OpenFeign clients.
 */
public record InternalUserResponse(
        UUID userId,
        KycStatus kycStatus,
        String email
) {
}
