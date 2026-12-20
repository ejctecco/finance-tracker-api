package com.ejctecco.finance;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The context only starts if Flyway applied the migrations and Hibernate's ddl-auto=validate passed. */
class ContextAndMigrationIT extends AbstractIntegrationTest {

    @Test
    void flywayAppliedAllMigrations() {
        List<String> versions = jdbc.sql(
                        "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank")
                .query(String.class).list();

        assertThat(versions).containsExactly("1", "2", "3", "4", "5");
    }

    @Test
    void expectedTablesExist() {
        List<String> tables = jdbc.sql(
                        "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")
                .query(String.class).list();

        assertThat(tables).contains("users", "accounts", "categories", "transactions", "budgets");
    }

    @Test
    void transactionShapeConstraintRejectsInconsistentRows() {
        var user = users.create();
        long account = data.account(user.id(), "Cash", "CASH");

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        data.transfer(user.id(), account, account, java.math.BigDecimal.ONE, java.time.LocalDate.now(), null))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void negativeBalanceOnlyAllowedForCreditCards() {
        var user = users.create();

        data.account(user.id(), "Card", "CREDIT_CARD", new java.math.BigDecimal("-10.00"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        data.account(user.id(), "Wallet", "CASH", new java.math.BigDecimal("-10.00")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
