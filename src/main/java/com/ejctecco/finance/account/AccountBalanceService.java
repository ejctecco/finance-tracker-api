package com.ejctecco.finance.account;

import com.ejctecco.finance.account.overdraft.OverdraftPolicyResolver;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Applies net balance deltas. Must be called inside the caller's transaction with the accounts
 * already locked ({@link AccountRepository#findAllByIdInAndUserIdOrderById}).
 */
@Service
public class AccountBalanceService {

    private final OverdraftPolicyResolver resolver;

    public AccountBalanceService(OverdraftPolicyResolver resolver) {
        this.resolver = resolver;
    }

    /** Adds each delta to its account and checks the overdraft policy once, against the final balance. */
    public void applyDeltas(Map<Account, BigDecimal> deltas) {
        deltas.forEach((account, delta) -> {
            BigDecimal newBalance = account.getBalance().add(delta);
            resolver.resolve(account.getType()).check(account, newBalance);
            account.setBalance(newBalance);
        });
    }
}
