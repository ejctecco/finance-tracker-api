package com.ejctecco.finance.account.overdraft;

import com.ejctecco.finance.account.Account;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** CREDIT_CARD: any balance is allowed. */
@Component
public class AllowOverdraftPolicy implements OverdraftPolicy {

    @Override
    public void check(Account account, BigDecimal newBalance) {
        // negative balances are allowed
    }
}
