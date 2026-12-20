package com.ejctecco.finance.transaction.strategy;

import com.ejctecco.finance.account.Account;
import java.math.BigDecimal;

/** A signed balance change on one account. */
public record BalanceEffect(Account account, BigDecimal delta) {

    public BalanceEffect negated() {
        return new BalanceEffect(account, delta.negate());
    }
}
