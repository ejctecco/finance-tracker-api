package com.ejctecco.finance.account.overdraft;

import com.ejctecco.finance.account.AccountType;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class OverdraftPolicyResolver {

    private final Map<AccountType, OverdraftPolicy> policies;

    @Autowired
    public OverdraftPolicyResolver(NoOverdraftPolicy noOverdraft, AllowOverdraftPolicy allowOverdraft) {
        this(Map.of(
                AccountType.CASH, noOverdraft,
                AccountType.BANK, noOverdraft,
                AccountType.CREDIT_CARD, allowOverdraft));
    }

    /** Fails fast if any {@link AccountType} has no policy. */
    public OverdraftPolicyResolver(Map<AccountType, OverdraftPolicy> policies) {
        for (AccountType type : AccountType.values()) {
            if (!policies.containsKey(type)) {
                throw new IllegalStateException("No overdraft policy configured for account type " + type);
            }
        }
        this.policies = new EnumMap<>(policies);
    }

    public OverdraftPolicy resolve(AccountType type) {
        return policies.get(type);
    }
}
