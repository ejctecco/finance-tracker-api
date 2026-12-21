package com.ejctecco.finance.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.ejctecco.finance.account.overdraft.InsufficientFundsException;
import com.ejctecco.finance.account.overdraft.OverdraftPolicy;
import com.ejctecco.finance.account.overdraft.OverdraftPolicyResolver;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AccountBalanceServiceTest {

    private final OverdraftPolicy policy = mock(OverdraftPolicy.class);
    private final OverdraftPolicyResolver resolver = new OverdraftPolicyResolver(Map.of(
            AccountType.CASH, policy, AccountType.BANK, policy, AccountType.CREDIT_CARD, policy));
    private final AccountBalanceService service = new AccountBalanceService(resolver);

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void addsDeltaAndChecksPolicyOncePerAccountWithFinalBalance() {
        Account a = new Account(1L, "A", AccountType.CASH, bd("100.00"));
        Account b = new Account(1L, "B", AccountType.BANK, bd("50.00"));
        Map<Account, BigDecimal> deltas = new LinkedHashMap<>();
        deltas.put(a, bd("-30.00"));
        deltas.put(b, bd("30.00"));

        service.applyDeltas(deltas);

        assertThat(a.getBalance()).isEqualByComparingTo("70.00");
        assertThat(b.getBalance()).isEqualByComparingTo("80.00");
        verify(policy, times(1)).check(eq(a), eq(a.getBalance()));
        verify(policy, times(1)).check(eq(b), eq(b.getBalance()));
    }

    @Test
    void propagatesPolicyViolation() {
        Account a = new Account(1L, "A", AccountType.CASH, bd("10.00"));
        org.mockito.Mockito.doThrow(new InsufficientFundsException("no"))
                .when(policy).check(any(), eq(bd("-5.00")));

        assertThatThrownBy(() -> service.applyDeltas(Map.of(a, bd("-15.00"))))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void emptyDeltasDoNothing() {
        service.applyDeltas(Map.of());
        org.mockito.Mockito.verifyNoInteractions(policy);
    }
}
