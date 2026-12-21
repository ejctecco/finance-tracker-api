package com.ejctecco.finance.transaction.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.transaction.TransactionType;
import java.util.List;
import org.junit.jupiter.api.Test;

class TransactionStrategyRegistryTest {

    @Test
    void resolvesEveryType() {
        var registry = new TransactionStrategyRegistry(
                List.of(new IncomeStrategy(), new ExpenseStrategy(), new TransferStrategy()));

        for (TransactionType type : TransactionType.values()) {
            assertThat(registry.get(type).type()).isEqualTo(type);
        }
    }

    @Test
    void failsWhenATypeHasNoStrategy() {
        assertThatThrownBy(() -> new TransactionStrategyRegistry(List.of(new IncomeStrategy(), new ExpenseStrategy())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TRANSFER");
    }

    @Test
    void failsOnDuplicateStrategy() {
        assertThatThrownBy(() -> new TransactionStrategyRegistry(
                List.of(new IncomeStrategy(), new IncomeStrategy(), new ExpenseStrategy(), new TransferStrategy())))
                .isInstanceOf(IllegalStateException.class);
    }
}
