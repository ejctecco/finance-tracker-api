package com.ejctecco.finance.transaction.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.account.Account;
import com.ejctecco.finance.account.AccountType;
import com.ejctecco.finance.transaction.Transaction;
import com.ejctecco.finance.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class IncomeStrategyTest {

    @Test
    void addsAmountToAccount() {
        Account a = new Account(1L, "A", AccountType.CASH, BigDecimal.ZERO);
        Transaction t = new Transaction(1L, TransactionType.INCOME, a, null, null,
                new BigDecimal("25.50"), LocalDate.now(), null);

        var effects = new IncomeStrategy().effects(t);

        assertThat(new IncomeStrategy().type()).isEqualTo(TransactionType.INCOME);
        assertThat(effects).containsExactly(new BalanceEffect(a, new BigDecimal("25.50")));
    }
}
