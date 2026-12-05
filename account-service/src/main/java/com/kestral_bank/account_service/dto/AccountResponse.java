package com.kestral_bank.account_service.dto;

import com.kestral_bank.account_service.entity.AccountStatus;
import com.kestral_bank.account_service.entity.AccountType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String nickname,
        String maskedAccountNumber,
        String ifscCode,
        AccountType accountType,
        BigDecimal interestRate,
        BigDecimal balance,
        AccountStatus status,
        Instant createdAt
) {
}
