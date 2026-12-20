package com.ejctecco.finance.account;

import com.ejctecco.finance.account.dto.AccountResponse;
import com.ejctecco.finance.common.web.Money;
import org.springframework.stereotype.Component;

@Component
public class AccountMapper {

    public AccountResponse toResponse(Account a) {
        return new AccountResponse(a.getId(), a.getName(), a.getType(), Money.scale(a.getBalance()),
                Money.scale(a.getInitialBalance()), a.getCreatedAt());
    }
}
