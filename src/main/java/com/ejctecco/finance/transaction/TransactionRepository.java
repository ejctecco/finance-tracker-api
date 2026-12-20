package com.ejctecco.finance.transaction;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    /** Paged listing; category is fetch-joined (to-one, so pagination stays in the database). */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Transaction> findAll(Specification<Transaction> spec, Pageable pageable);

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
