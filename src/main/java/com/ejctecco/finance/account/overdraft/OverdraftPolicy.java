package com.ejctecco.finance.account.overdraft;

import com.ejctecco.finance.account.Account;
import java.math.BigDecimal;

/** Decides whether an account may end up with the given balance. */
public interface OverdraftPolicy {

    /** @throws InsufficientFundsException if {@code newBalance} is not allowed for the account */
    void check(Account account, BigDecimal newBalance);
}
