package com.ejctecco.finance.transaction;

import com.ejctecco.finance.common.web.Money;
import com.ejctecco.finance.transaction.dto.TransactionResponse;
import org.springframework.stereotype.Component;

@Component
public class TransactionMapper {

    /** The category must be initialized (fetch-joined or loaded) when present. */
    public TransactionResponse toResponse(Transaction t) {
        return new TransactionResponse(
                t.getId(),
                t.getType(),
                t.getAccount().getId(),
                t.getDestinationAccount() == null ? null : t.getDestinationAccount().getId(),
                t.getCategory() == null ? null : t.getCategory().getId(),
                t.getCategory() == null ? null : t.getCategory().getName(),
                Money.scale(t.getAmount()),
                t.getDate(),
                t.getDescription(),
                t.getCreatedAt());
    }
}
