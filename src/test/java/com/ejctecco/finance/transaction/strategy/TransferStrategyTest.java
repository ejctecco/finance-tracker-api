package com.ejctecco.finance.transaction.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.account.Account;
import com.ejctecco.finance.account.AccountType;
import com.ejctecco.finance.transaction.Transaction;
import com.ejctecco.finance.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TransferStrategyTest {

    @Test
    void debitsSourceAndCreditsDestination() {
        Account src = new Account(1L, "S", AccountType.BANK, BigDecimal.TEN);
        Account dst = new Account(1L, "D", AccountType.CASH, BigDecimal.ZERO);
        Transaction t = new Transaction(1L, TransactionType.TRANSFER, src, dst, null,
                new BigDecimal("3.00"), LocalDate.now(), null);

        var effects = new TransferStrategy().effects(t);

        assertThat(new TransferStrategy().type()).isEqualTo(TransactionType.TRANSFER);
        assertThat(effects).containsExactly(
                new BalanceEffect(src, new BigDecimal("-3.00")),
                new BalanceEffect(dst, new BigDecimal("3.00")));
        assertThat(effects.get(0).negated().delta()).isEqualByComparingTo("3.00");
    }
}
