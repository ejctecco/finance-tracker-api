package com.ejctecco.finance.transaction;

import com.ejctecco.finance.account.Account;
import com.ejctecco.finance.account.AccountBalanceService;
import com.ejctecco.finance.account.AccountRepository;
import com.ejctecco.finance.category.Category;
import com.ejctecco.finance.category.CategoryService;
import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.NotFoundException;
import com.ejctecco.finance.transaction.dto.CreateTransactionRequest;
import com.ejctecco.finance.transaction.dto.CreateTransferRequest;
import com.ejctecco.finance.transaction.dto.UpdateTransactionRequest;
import com.ejctecco.finance.transaction.strategy.BalanceEffect;
import com.ejctecco.finance.transaction.strategy.TransactionStrategyRegistry;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every write operation is one transaction: lock all involved accounts (ordered by id), compute
 * net balance effects through the strategies, apply them once, then persist the movement. Any
 * failure rolls everything back.
 */
@Service
public class TransactionService {

    private final TransactionRepository repository;
    private final AccountRepository accounts;
    private final AccountBalanceService balances;
    private final CategoryService categories;
    private final TransactionStrategyRegistry strategies;

    public TransactionService(TransactionRepository repository, AccountRepository accounts,
                              AccountBalanceService balances, CategoryService categories,
                              TransactionStrategyRegistry strategies) {
        this.repository = repository;
        this.accounts = accounts;
        this.balances = balances;
        this.categories = categories;
        this.strategies = strategies;
    }

    @Transactional
    public Transaction create(Long userId, CreateTransactionRequest request) {
        if (request.type() == TransactionType.TRANSFER) {
            throw new BadRequestException("Use POST /api/transfers to create transfers");
        }
        Category category = categories.getOwned(request.categoryId(), userId);
        requireCategoryMatches(category, request.type());
        Map<Long, Account> locked = lock(userId, Set.of(request.accountId()));

        Transaction t = new Transaction(userId, request.type(), locked.get(request.accountId()), null,
                category, request.amount(), request.date(), request.description());
        applyNet(locked, strategies.get(t.getType()).effects(t), List.of());
        return repository.save(t);
    }

    @Transactional
    public Transaction transfer(Long userId, CreateTransferRequest request) {
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            throw new BadRequestException("Source and destination accounts must be different");
        }
        Map<Long, Account> locked = lock(userId, Set.of(request.sourceAccountId(), request.destinationAccountId()));

        Transaction t = new Transaction(userId, TransactionType.TRANSFER,
                locked.get(request.sourceAccountId()), locked.get(request.destinationAccountId()), null,
                request.amount(), request.date(), request.description());
        applyNet(locked, strategies.get(t.getType()).effects(t), List.of());
        return repository.save(t);
    }

    @Transactional(readOnly = true)
    public Transaction get(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId).orElseThrow(TransactionService::notFound);
    }

    @Transactional
    public Transaction update(Long userId, Long id, UpdateTransactionRequest request) {
        TransactionRepository.Footprint fp = repository.findFootprint(id, userId)
                .orElseThrow(TransactionService::notFound);
        if (request.type() != null && request.type() != fp.type()) {
            throw new BadRequestException("The transaction type cannot be changed");
        }
        boolean transfer = fp.type() == TransactionType.TRANSFER;
        if (transfer && (request.categoryId() != null || request.accountId() != null)) {
            throw new BadRequestException("categoryId and accountId cannot be changed on a transfer");
        }
        Category newCategory = null;
        if (request.categoryId() != null) {
            newCategory = categories.getOwned(request.categoryId(), userId);
            requireCategoryMatches(newCategory, fp.type());
        }

        Set<Long> ids = new TreeSet<>();
        ids.add(fp.accountId());
        if (fp.destinationAccountId() != null) {
            ids.add(fp.destinationAccountId());
        }
        if (request.accountId() != null) {
            ids.add(request.accountId());
        }
        Map<Long, Account> locked = lock(userId, ids);

        Transaction t = loadConsistent(userId, id, fp);
        List<BalanceEffect> before = strategies.get(t.getType()).effects(t);
        if (newCategory != null) {
            t.setCategory(newCategory);
        }
        if (request.accountId() != null) {
            t.setAccount(locked.get(request.accountId()));
        }
        t.setAmount(request.amount());
        t.setDate(request.date());
        t.setDescription(request.description());
        List<BalanceEffect> after = strategies.get(t.getType()).effects(t);

        applyNet(locked, after, before);
        return repository.save(t);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        TransactionRepository.Footprint fp = repository.findFootprint(id, userId)
                .orElseThrow(TransactionService::notFound);
        Set<Long> ids = new TreeSet<>();
        ids.add(fp.accountId());
        if (fp.destinationAccountId() != null) {
            ids.add(fp.destinationAccountId());
        }
        Map<Long, Account> locked = lock(userId, ids);

        Transaction t = loadConsistent(userId, id, fp);
        applyNet(locked, List.of(), strategies.get(t.getType()).effects(t));
        repository.delete(t);
    }

    /** Locks the accounts (ordered by id); throws 404 if any is missing or belongs to someone else. */
    private Map<Long, Account> lock(Long userId, Set<Long> ids) {
        List<Account> found = accounts.findAllByIdInAndUserIdOrderById(ids, userId);
        if (found.size() != ids.size()) {
            throw new NotFoundException("Account not found");
        }
        Map<Long, Account> byId = new LinkedHashMap<>();
        found.forEach(a -> byId.put(a.getId(), a));
        return byId;
    }

    /** Reads the transaction after locking; its accounts must be the ones that were locked. */
    private Transaction loadConsistent(Long userId, Long id, TransactionRepository.Footprint fp) {
        Transaction t = repository.findByIdAndUserId(id, userId).orElseThrow(TransactionService::notFound);
        Long dest = t.getDestinationAccount() == null ? null : t.getDestinationAccount().getId();
        if (!t.getAccount().getId().equals(fp.accountId())
                || (dest == null ? fp.destinationAccountId() != null : !dest.equals(fp.destinationAccountId()))) {
            throw new ConflictException("The transaction was modified concurrently, retry");
        }
        return t;
    }

    /** Aggregates (add - subtract) per account and applies them in a single call. */
    private void applyNet(Map<Long, Account> locked, List<BalanceEffect> add, List<BalanceEffect> subtract) {
        Map<Long, BigDecimal> net = new TreeMap<>();
        add.forEach(e -> net.merge(e.account().getId(), e.delta(), BigDecimal::add));
        subtract.forEach(e -> {
            BalanceEffect negated = e.negated();
            net.merge(negated.account().getId(), negated.delta(), BigDecimal::add);
        });
        Map<Account, BigDecimal> deltas = new LinkedHashMap<>();
        net.forEach((accountId, delta) -> {
            if (delta.signum() != 0) {
                deltas.put(locked.get(accountId), delta);
            }
        });
        balances.applyDeltas(deltas);
    }

    private static void requireCategoryMatches(Category category, TransactionType type) {
        if (!category.getType().name().equals(type.name())) {
            throw new BadRequestException("Category type " + category.getType() + " does not match " + type);
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Transaction not found");
    }
}
