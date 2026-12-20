package com.ejctecco.finance.account.dto;

import com.ejctecco.finance.account.AccountType;
import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(Long id, String name, AccountType type, BigDecimal balance,
                              BigDecimal initialBalance, Instant createdAt) {
}
