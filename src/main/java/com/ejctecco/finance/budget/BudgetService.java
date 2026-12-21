package com.ejctecco.finance.budget;

import com.ejctecco.finance.category.Category;
import com.ejctecco.finance.category.CategoryService;
import com.ejctecco.finance.category.CategoryType;
import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.NotFoundException;
import com.ejctecco.finance.common.web.YearMonthParam;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    private static final String UNIQUE_CONSTRAINT = "ux_budgets_user_category_month";

    private final BudgetRepository repository;
    private final CategoryService categoryService;
    private final JdbcClient jdbc;

    public BudgetService(BudgetRepository repository, CategoryService categoryService, JdbcClient jdbc) {
        this.repository = repository;
        this.categoryService = categoryService;
        this.jdbc = jdbc;
    }

    @Transactional
    public BudgetView create(Long userId, Long categoryId, String month, BigDecimal amount) {
        YearMonth ym = YearMonthParam.parse("month", month);
        Category category = categoryService.getOwned(categoryId, userId);
        if (category.getType() != CategoryType.EXPENSE) {
            throw new BadRequestException("Budgets can only be set on EXPENSE categories");
        }
        LocalDate first = ym.atDay(1);
        if (repository.existsByUserIdAndCategoryIdAndBudgetMonth(userId, categoryId, first)) {
            throw duplicate();
        }
        Budget saved;
        try {
            saved = repository.saveAndFlush(new Budget(userId, categoryId, first, amount));
        } catch (DataIntegrityViolationException e) {
            if (isUniqueViolation(e)) {
                throw duplicate();
            }
            throw e; // e.g. FK violation: handled by the global fallback (409, no internal details)
        }
        return new BudgetView(saved, category.getName(), spentFor(userId, categoryId, ym));
    }

    @Transactional(readOnly = true)
    public List<BudgetView> list(Long userId, String month) {
        YearMonth ym = YearMonthParam.parse("month", month);
        List<Budget> budgets = repository.findAllByUserIdAndBudgetMonthOrderByIdAsc(userId, ym.atDay(1));
        if (budgets.isEmpty()) {
            return List.of();
        }
        Map<Long, String> names = categoryService.list(userId, null).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
        Map<Long, BigDecimal> spent = spentByCategory(userId, ym);
        return budgets.stream()
                .map(b -> new BudgetView(b, names.get(b.getCategoryId()),
                        spent.getOrDefault(b.getCategoryId(), BigDecimal.ZERO.setScale(2))))
                .toList();
    }

    @Transactional
    public BudgetView update(Long id, Long userId, BigDecimal amount) {
        Budget budget = getOwned(id, userId);
        budget.setAmount(amount);
        repository.saveAndFlush(budget);
        return view(budget, userId);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        repository.delete(getOwned(id, userId));
        repository.flush();
    }

    private Budget getOwned(Long id, Long userId) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Budget not found"));
    }

    private BudgetView view(Budget b, Long userId) {
        Category category = categoryService.getOwned(b.getCategoryId(), userId);
        return new BudgetView(b, category.getName(),
                spentFor(userId, b.getCategoryId(), YearMonth.from(b.getBudgetMonth())));
    }

    private BigDecimal spentFor(Long userId, Long categoryId, YearMonth ym) {
        return spentByCategory(userId, ym).getOrDefault(categoryId, BigDecimal.ZERO.setScale(2));
    }

    /** One grouped query: total EXPENSE per category for the user in the month. */
    private Map<Long, BigDecimal> spentByCategory(Long userId, YearMonth ym) {
        Map<Long, BigDecimal> result = new HashMap<>();
        jdbc.sql("""
                        SELECT category_id, COALESCE(SUM(amount), 0) AS total
                        FROM transactions
                        WHERE user_id = :userId AND type = 'EXPENSE'
                          AND transaction_date >= :from AND transaction_date < :to
                        GROUP BY category_id""")
                .param("userId", userId)
                .param("from", ym.atDay(1))
                .param("to", ym.plusMonths(1).atDay(1))
                .query((rs, n) -> {
                    result.put(rs.getLong("category_id"), rs.getBigDecimal("total"));
                    return null;
                })
                .list();
        return result;
    }

    /** True when the root cause is a violation of the budgets unique constraint. */
    static boolean isUniqueViolation(DataIntegrityViolationException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve
                    && cve.getConstraintName() != null
                    && cve.getConstraintName().toLowerCase(java.util.Locale.ROOT).contains(UNIQUE_CONSTRAINT)) {
                return true;
            }
        }
        return false;
    }

    private static ConflictException duplicate() {
        return new ConflictException("A budget for this category and month already exists");
    }
}
