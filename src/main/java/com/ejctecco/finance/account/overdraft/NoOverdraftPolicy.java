package com.ejctecco.finance.account.overdraft;

import com.ejctecco.finance.account.Account;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** CASH and BANK: the balance can never be negative. */
@Component
public class NoOverdraftPolicy implements OverdraftPolicy {

    @Override
    public void check(Account account, BigDecimal newBalance) {
        if (newBalance.signum() < 0) {
            throw new InsufficientFundsException(
                    "Insufficient funds in account " + account.getId());
        }
    }
}
