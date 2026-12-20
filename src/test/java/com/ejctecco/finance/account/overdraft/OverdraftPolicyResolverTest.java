package com.ejctecco.finance.account.overdraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.account.AccountType;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OverdraftPolicyResolverTest {

    private final NoOverdraftPolicy no = new NoOverdraftPolicy();
    private final AllowOverdraftPolicy allow = new AllowOverdraftPolicy();

    @Test
    void resolvesAPolicyForEveryAccountType() {
        OverdraftPolicyResolver resolver = new OverdraftPolicyResolver(no, allow);
        for (AccountType type : AccountType.values()) {
            assertThat(resolver.resolve(type)).as(type.name()).isNotNull();
        }
        assertThat(resolver.resolve(AccountType.CASH)).isSameAs(no);
        assertThat(resolver.resolve(AccountType.BANK)).isSameAs(no);
        assertThat(resolver.resolve(AccountType.CREDIT_CARD)).isSameAs(allow);
    }

    @Test
    void failsFastWhenATypeHasNoPolicy() {
        Map<AccountType, OverdraftPolicy> incomplete = new EnumMap<>(AccountType.class);
        incomplete.put(AccountType.CASH, no);
        assertThatThrownBy(() -> new OverdraftPolicyResolver(incomplete))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BANK");
    }
}
