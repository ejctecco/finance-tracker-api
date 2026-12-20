package com.ejctecco.finance.transaction.strategy;

import com.ejctecco.finance.transaction.Transaction;
import com.ejctecco.finance.transaction.TransactionType;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TransferStrategy implements TransactionStrategy {

    @Override
    public TransactionType type() {
        return TransactionType.TRANSFER;
    }

    @Override
    public List<BalanceEffect> effects(Transaction t) {
        return List.of(
                new BalanceEffect(t.getAccount(), t.getAmount().negate()),
                new BalanceEffect(t.getDestinationAccount(), t.getAmount()));
    }
}
