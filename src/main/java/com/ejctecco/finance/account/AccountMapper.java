package com.ejctecco.finance.account;

import com.ejctecco.finance.account.dto.AccountResponse;
import org.springframework.stereotype.Component;

@Component
public class AccountMapper {

    public AccountResponse toResponse(Account a) {
        return new AccountResponse(a.getId(), a.getName(), a.getType(), a.getBalance(),
                a.getInitialBalance(), a.getCreatedAt());
    }
}
