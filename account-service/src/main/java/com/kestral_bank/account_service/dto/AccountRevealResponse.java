package com.kestral_bank.account_service.dto;

import java.util.UUID;

public record AccountRevealResponse(
        UUID id,
        String nickname,
        String accountNumber,
        String ifscCode
) {
}
