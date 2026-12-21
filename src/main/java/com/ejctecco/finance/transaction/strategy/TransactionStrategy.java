package com.ejctecco.finance.transaction.strategy;

import com.ejctecco.finance.transaction.Transaction;
import com.ejctecco.finance.transaction.TransactionType;
import java.util.List;

/** Strategy: how a transaction type affects account balances. */
public interface TransactionStrategy {

    TransactionType type();

    List<BalanceEffect> effects(Transaction t);
}
