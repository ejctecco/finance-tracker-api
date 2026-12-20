package com.ejctecco.finance.transaction;

import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;

/** Composable filters for the transaction listing. Null arguments yield a no-op specification. */
public final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    public static Specification<Transaction> belongsTo(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("userId"), userId);
    }

    /** Matches the source account OR the destination account (incoming and outgoing transfers). */
    public static Specification<Transaction> involvesAccount(Long accountId) {
        if (accountId == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.or(
                cb.equal(root.get("account").get("id"), accountId),
                cb.equal(root.get("destinationAccount").get("id"), accountId));
    }

    public static Specification<Transaction> inCategory(Long categoryId) {
        if (categoryId == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId);
    }

    public static Specification<Transaction> ofType(TransactionType type) {
        if (type == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.equal(root.get("type"), type);
    }

    public static Specification<Transaction> dateFrom(LocalDate from) {
        if (from == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("date"), from);
    }

    public static Specification<Transaction> dateTo(LocalDate to) {
        if (to == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("date"), to);
    }
}
