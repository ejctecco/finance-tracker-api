package com.ejctecco.finance.budget;

import com.ejctecco.finance.common.error.BadRequestException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.regex.Pattern;

/** Strict YYYY-MM parsing and formatting. */
public final class BudgetMonth {

    private static final Pattern FORMAT = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private BudgetMonth() {
    }

    public static YearMonth parse(String value) {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new BadRequestException("month must have the format YYYY-MM");
        }
        try {
            return YearMonth.parse(value);
        } catch (DateTimeException e) {
            throw new BadRequestException("month must have the format YYYY-MM", e);
        }
    }

    public static String format(LocalDate firstDay) {
        return YearMonth.from(firstDay).toString();
    }
}
