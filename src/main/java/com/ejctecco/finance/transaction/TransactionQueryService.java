package com.ejctecco.finance.transaction;

import static com.ejctecco.finance.transaction.TransactionSpecifications.belongsTo;
import static com.ejctecco.finance.transaction.TransactionSpecifications.dateFrom;
import static com.ejctecco.finance.transaction.TransactionSpecifications.dateTo;
import static com.ejctecco.finance.transaction.TransactionSpecifications.inCategory;
import static com.ejctecco.finance.transaction.TransactionSpecifications.involvesAccount;
import static com.ejctecco.finance.transaction.TransactionSpecifications.ofType;

import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.common.web.PageParams;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionQueryService {

    private static final Sort ORDER = Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"));

    private final TransactionRepository repository;

    public TransactionQueryService(TransactionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<Transaction> search(Long userId, Long accountId, Long categoryId, TransactionType type,
                                    LocalDate from, LocalDate to, PageParams params) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        var spec = belongsTo(userId)
                .and(involvesAccount(accountId))
                .and(inCategory(categoryId))
                .and(ofType(type))
                .and(dateFrom(from))
                .and(dateTo(to));
        return repository.findAll(spec, params.toPageable(ORDER));
    }
}
