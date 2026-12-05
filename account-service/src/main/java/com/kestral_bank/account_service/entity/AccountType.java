package com.kestral_bank.account_service.entity;

import java.math.BigDecimal;

/**
 * Supported bank account types with their default annual interest rates.
 */
public enum AccountType {
    SAVINGS(new BigDecimal("3.50")),
    CURRENT(new BigDecimal("0.00")),
    FD(new BigDecimal("7.25"));

    private final BigDecimal defaultInterestRate;

    AccountType(BigDecimal defaultInterestRate) {
        this.defaultInterestRate = defaultInterestRate;
    }

    public BigDecimal getDefaultInterestRate() {
        return defaultInterestRate;
    }
}
