package com.ejctecco.finance.budget;

import java.time.LocalDate;
import java.time.YearMonth;

/** YYYY-MM formatting of budget months (parsing lives in {@code YearMonthParam}). */
public final class BudgetMonth {

    private BudgetMonth() {
    }

    public static String format(LocalDate firstDay) {
        return YearMonth.from(firstDay).toString();
    }
}
