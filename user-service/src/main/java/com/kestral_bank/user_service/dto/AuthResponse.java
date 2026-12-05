package com.kestral_bank.user_service.dto;

public record AuthResponse(
        boolean requiresTwoFactor,
        String accessToken,
        String refreshToken,
        String devOtp,
        UserProfileResponse user
) {
}
