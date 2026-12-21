package com.ejctecco.finance.account.dto;

import com.ejctecco.finance.account.AccountType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull AccountType type,
        @Digits(integer = 15, fraction = 2) BigDecimal initialBalance) {
}
