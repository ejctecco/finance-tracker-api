package com.ejctecco.finance.budget;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ejctecco.finance.category.Category;
import com.ejctecco.finance.category.CategoryService;
import com.ejctecco.finance.category.CategoryType;
import com.ejctecco.finance.common.error.ConflictException;
import java.math.BigDecimal;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

class BudgetServiceTest {

    private BudgetRepository repository;
    private BudgetService service;

    @BeforeEach
    void setUp() {
        repository = mock(BudgetRepository.class);
        CategoryService categories = mock(CategoryService.class);
        when(categories.getOwned(1L, 7L)).thenReturn(new Category(7L, "Food", CategoryType.EXPENSE));
        service = new BudgetService(repository, categories, mock(JdbcClient.class));
    }

    private static DataIntegrityViolationException violation(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException("x"), constraint));
    }

    @Test
    void uniqueViolationOnInsertIsReportedAsDuplicate() {
        when(repository.saveAndFlush(any())).thenThrow(violation("ux_budgets_user_category_month"));

        assertThatThrownBy(() -> service.create(7L, 1L, "2026-03", new BigDecimal("10.00")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void foreignKeyViolationIsNotReportedAsDuplicate() {
        DataIntegrityViolationException fk = violation("budgets_category_id_fkey");
        when(repository.saveAndFlush(any())).thenThrow(fk);

        assertThatThrownBy(() -> service.create(7L, 1L, "2026-03", new BigDecimal("10.00")))
                .isSameAs(fk);
    }
}
