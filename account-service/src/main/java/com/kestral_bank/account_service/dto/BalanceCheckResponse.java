package com.kestral_bank.account_service.dto;

import com.kestral_bank.account_service.entity.AccountStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record BalanceCheckResponse(
        UUID accountId,
        boolean sufficient,
        BigDecimal availableBalance,
        AccountStatus status
) {
}
