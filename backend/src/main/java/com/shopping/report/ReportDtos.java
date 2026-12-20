package com.shopping.report;

import java.math.BigDecimal;

public final class ReportDtos {

    private ReportDtos() {
    }

    public record TopProduct(
            int productId,
            String productName,
            long unitsSold,
            BigDecimal salesAmount
    ) {
    }

    public record RepurchaseReport(
            long totalCustomers,
            long repeatCustomers,
            BigDecimal repurchaseRate
    ) {
    }

    public record SalesPoint(
            String period,
            BigDecimal amount,
            BigDecimal cumulativeAmount
    ) {
    }
}

