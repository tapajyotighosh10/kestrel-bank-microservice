package com.kestral_bank.account_service.dto;

import java.math.BigDecimal;

public record MonthlyChartPoint(
        String month,
        BigDecimal income,
        BigDecimal expense
) {
}
