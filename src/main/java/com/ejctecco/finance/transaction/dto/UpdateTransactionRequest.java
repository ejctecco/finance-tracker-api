package com.ejctecco.finance.transaction.dto;

import com.ejctecco.finance.transaction.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** type, categoryId and accountId are optional; type must match the stored type if present. */
public record UpdateTransactionRequest(
        TransactionType type,
        @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @NotNull LocalDate date,
        @Size(max = 255) String description,
        Long categoryId,
        Long accountId) {
}
