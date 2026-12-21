package com.ejctecco.finance.budget;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BudgetCalculatorTest {

    @Test
    void remainingIsAmountMinusSpent() {
        assertThat(BudgetCalculator.remaining(new BigDecimal("100.00"), new BigDecimal("30.50")))
                .isEqualByComparingTo("69.50");
    }

    @Test
    void remainingCanBeNegative() {
        assertThat(BudgetCalculator.remaining(new BigDecimal("100.00"), new BigDecimal("130.00")))
                .isEqualByComparingTo("-30.00");
    }

    @Test
    void percentUsedZeroWhenNothingSpent() {
        assertThat(BudgetCalculator.percentUsed(new BigDecimal("100.00"), BigDecimal.ZERO))
                .isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void percentUsedRoundsHalfUpToTwoDecimals() {
        // 1/3 -> 33.33 ; 2/3 -> 66.67 ; 0.005/... boundary: 1.00 of 800.00 = 0.125 -> 0.13
        assertThat(BudgetCalculator.percentUsed(new BigDecimal("3.00"), new BigDecimal("1.00")))
                .isEqualTo(new BigDecimal("33.33"));
        assertThat(BudgetCalculator.percentUsed(new BigDecimal("3.00"), new BigDecimal("2.00")))
                .isEqualTo(new BigDecimal("66.67"));
        assertThat(BudgetCalculator.percentUsed(new BigDecimal("800.00"), new BigDecimal("1.00")))
                .isEqualTo(new BigDecimal("0.13"));
    }

    @Test
    void percentUsedCanExceedHundred() {
        assertThat(BudgetCalculator.percentUsed(new BigDecimal("100.00"), new BigDecimal("150.00")))
                .isEqualTo(new BigDecimal("150.00"));
    }
}
