package com.kestral_bank.account_service.dto;

import com.kestral_bank.account_service.entity.EntryType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEntryResponse(
        UUID id,
        UUID accountId,
        UUID transactionRef,
        EntryType entryType,
        String paymentMode,
        String status,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String category,
        String description,
        Instant createdAt
) {
}
