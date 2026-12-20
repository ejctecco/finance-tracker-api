package com.ejctecco.finance.account.overdraft;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.account.Account;
import com.ejctecco.finance.account.AccountType;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OverdraftPolicyTest {

    private final Account account = new Account(1L, "Main", AccountType.CASH, BigDecimal.TEN);

    @Test
    void noOverdraftRejectsNegativeBalance() {
        assertThatThrownBy(() -> new NoOverdraftPolicy().check(account, new BigDecimal("-0.01")))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void noOverdraftAcceptsZeroAndPositive() {
        NoOverdraftPolicy policy = new NoOverdraftPolicy();
        assertThatCode(() -> policy.check(account, BigDecimal.ZERO)).doesNotThrowAnyException();
        assertThatCode(() -> policy.check(account, new BigDecimal("5.00"))).doesNotThrowAnyException();
    }

    @Test
    void allowOverdraftAcceptsNegativeBalance() {
        assertThatCode(() -> new AllowOverdraftPolicy().check(account, new BigDecimal("-1000.00")))
                .doesNotThrowAnyException();
    }
}
