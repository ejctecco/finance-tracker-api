package com.ejctecco.finance.budget;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pure budget arithmetic. */
public final class BudgetCalculator {

    private BudgetCalculator() {
    }

    /** amount - spent; may be negative. */
    public static BigDecimal remaining(BigDecimal amount, BigDecimal spent) {
        return amount.subtract(spent);
    }

    /** spent / amount * 100, scale 2, HALF_UP. amount must be positive. */
    public static BigDecimal percentUsed(BigDecimal amount, BigDecimal spent) {
        return spent.multiply(BigDecimal.valueOf(100)).divide(amount, 2, RoundingMode.HALF_UP);
    }
}
