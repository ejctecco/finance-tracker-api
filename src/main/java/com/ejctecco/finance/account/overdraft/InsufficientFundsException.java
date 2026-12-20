package com.ejctecco.finance.account.overdraft;

import com.ejctecco.finance.common.error.BusinessRuleException;

public class InsufficientFundsException extends BusinessRuleException {

    public InsufficientFundsException(String message) {
        super(message);
    }
}
