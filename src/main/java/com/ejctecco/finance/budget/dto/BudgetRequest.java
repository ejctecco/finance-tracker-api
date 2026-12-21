package com.ejctecco.finance.budget.dto;

import com.ejctecco.finance.common.web.YearMonthParam;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record BudgetRequest(
        @NotNull Long categoryId,
        @NotNull @Pattern(regexp = YearMonthParam.REGEX, message = YearMonthParam.VALIDATION_MESSAGE) String month,
        @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount) {
}
