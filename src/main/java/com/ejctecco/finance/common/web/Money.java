package com.ejctecco.finance.common.web;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Monetary amounts are exposed with a fixed scale of 2, whatever form they were received in. */
public final class Money {

    public static final int SCALE = 2;

    private Money() {
    }

    /** Null-safe; amounts are validated to at most 2 decimals, so no rounding happens in practice. */
    public static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
