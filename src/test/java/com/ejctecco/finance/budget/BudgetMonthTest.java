package com.ejctecco.finance.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.common.error.BadRequestException;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class BudgetMonthTest {

    @Test
    void parsesStrictFormat() {
        assertThat(BudgetMonth.parse("2026-03")).isEqualTo(YearMonth.of(2026, 3));
    }

    @Test
    void rejectsMalformed() {
        for (String bad : new String[] {null, "", "2026-3", "2026-13", "2026-00", "26-03", "2026-03-01", " 2026-03", "abcd-ef"}) {
            assertThatThrownBy(() -> BudgetMonth.parse(bad)).isInstanceOf(BadRequestException.class);
        }
    }
}
