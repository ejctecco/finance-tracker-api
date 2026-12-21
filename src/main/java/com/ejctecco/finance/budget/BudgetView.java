package com.ejctecco.finance.budget;

import java.math.BigDecimal;

/** A budget together with its category name and the amount spent in its month. */
public record BudgetView(Budget budget, String categoryName, BigDecimal spent) {
}
