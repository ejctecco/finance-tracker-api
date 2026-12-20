package com.ejctecco.finance.transaction.strategy;

import com.ejctecco.finance.transaction.TransactionType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Resolves the strategy for a type. Fails at startup if any {@link TransactionType} has none. */
@Component
public class TransactionStrategyRegistry {

    private final Map<TransactionType, TransactionStrategy> strategies = new EnumMap<>(TransactionType.class);

    public TransactionStrategyRegistry(List<TransactionStrategy> all) {
        for (TransactionStrategy s : all) {
            if (strategies.put(s.type(), s) != null) {
                throw new IllegalStateException("Duplicate strategy for " + s.type());
            }
        }
        for (TransactionType type : TransactionType.values()) {
            if (!strategies.containsKey(type)) {
                throw new IllegalStateException("No TransactionStrategy registered for " + type);
            }
        }
    }

    public TransactionStrategy get(TransactionType type) {
        return strategies.get(type);
    }
}
