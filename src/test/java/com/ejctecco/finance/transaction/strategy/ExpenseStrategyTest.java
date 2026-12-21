package com.ejctecco.finance.transaction.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.account.Account;
import com.ejctecco.finance.account.AccountType;
import com.ejctecco.finance.transaction.Transaction;
import com.ejctecco.finance.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ExpenseStrategyTest {

    @Test
    void subtractsAmountFromAccount() {
        Account a = new Account(1L, "A", AccountType.CASH, BigDecimal.TEN);
        Transaction t = new Transaction(1L, TransactionType.EXPENSE, a, null, null,
                new BigDecimal("4.25"), LocalDate.now(), null);

        var effects = new ExpenseStrategy().effects(t);

        assertThat(new ExpenseStrategy().type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(effects).containsExactly(new BalanceEffect(a, new BigDecimal("-4.25")));
    }
}
