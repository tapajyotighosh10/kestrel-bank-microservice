package com.kestral_bank.account_service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record DepositRequest(
        @NotNull(message = "Deposit amount is required")
        @DecimalMin(value = "100.00", message = "Minimum deposit amount is 100.00")
        BigDecimal amount
) {
}
