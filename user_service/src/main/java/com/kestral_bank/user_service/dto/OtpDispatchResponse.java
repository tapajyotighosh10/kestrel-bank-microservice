package com.kestral_bank.user_service.dto;

import com.kestral_bank.user_service.entity.OtpPurpose;

public record OtpDispatchResponse(
        String target,
        OtpPurpose purpose,
        int expiresInSeconds,
        String devOtp
) {
}
