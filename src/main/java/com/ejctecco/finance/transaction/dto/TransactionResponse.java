package com.ejctecco.finance.transaction.dto;

import com.ejctecco.finance.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record TransactionResponse(
        Long id,
        TransactionType type,
        Long accountId,
        Long destinationAccountId,
        Long categoryId,
        String categoryName,
        BigDecimal amount,
        LocalDate date,
        String description,
        Instant createdAt) {
}
