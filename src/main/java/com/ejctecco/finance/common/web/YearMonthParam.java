package com.ejctecco.finance.common.web;

import com.ejctecco.finance.common.error.BadRequestException;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.regex.Pattern;

/** Single, strict YYYY-MM parser shared by budgets and reports (rejects "2026-1", "2026-13", "2026-01-01"). */
public final class YearMonthParam {

    /** Same format as a regex, for Bean Validation annotations on request bodies. */
    public static final String REGEX = "^\\d{4}-(0[1-9]|1[0-2])$";

    /** Message used by Bean Validation annotations (the field name is already in errors[].field). */
    public static final String VALIDATION_MESSAGE = "must have the format YYYY-MM";

    private static final Pattern FORMAT = Pattern.compile(REGEX);

    private YearMonthParam() {
    }

    public static YearMonth parse(String paramName, String value) {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw invalid(paramName, null);
        }
        try {
            return YearMonth.parse(value);
        } catch (DateTimeException e) {
            throw invalid(paramName, e);
        }
    }

    private static BadRequestException invalid(String paramName, Throwable cause) {
        String message = "'" + paramName + "' " + VALIDATION_MESSAGE;
        return cause == null ? new BadRequestException(message) : new BadRequestException(message, cause);
    }
}
