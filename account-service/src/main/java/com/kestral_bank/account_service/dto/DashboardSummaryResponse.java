package com.kestral_bank.account_service.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardSummaryResponse(
        BigDecimal netBalance,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        List<MonthlyChartPoint> monthlyChartData,
        List<LedgerEntryResponse> recentTransactions
) {
}
