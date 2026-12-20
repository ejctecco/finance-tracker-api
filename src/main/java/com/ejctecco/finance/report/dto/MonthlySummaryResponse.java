package com.ejctecco.finance.report.dto;

import java.math.BigDecimal;

/** {@code month} is formatted as YYYY-MM. */
public record MonthlySummaryResponse(String month, BigDecimal income, BigDecimal expense, BigDecimal net) {
}
