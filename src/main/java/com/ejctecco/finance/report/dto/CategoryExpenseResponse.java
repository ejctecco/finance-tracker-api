package com.ejctecco.finance.report.dto;

import java.math.BigDecimal;

public record CategoryExpenseResponse(Long categoryId, String categoryName, BigDecimal total) {
}
