package com.ejctecco.finance.transaction;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** Loads the transaction with its category (needed for categoryName). Accounts stay lazy. */
    @EntityGraph(attributePaths = "category")
    Optional<Transaction> findByIdAndUserId(Long id, Long userId);

    /**
     * Reads only ids and type (no entities), so no account proxies enter the persistence context
     * before the accounts are locked.
     */
    @Query("""
            select new com.ejctecco.finance.transaction.TransactionRepository$Footprint(
                t.type, t.account.id, t.destinationAccount.id)
            from Transaction t where t.id = :id and t.userId = :userId""")
    Optional<Footprint> findFootprint(@Param("id") Long id, @Param("userId") Long userId);

    record Footprint(TransactionType type, Long accountId, Long destinationAccountId) {
    }
}
