package com.ejctecco.finance.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Test helper: raw SQL inserts. It does NOT go through services, so balances are not updated by
 * {@code transaction(...)}; set them explicitly when a test needs it. Types are plain strings
 * (e.g. "CASH", "EXPENSE") so the helper does not depend on feature packages.
 */
public class TestData {

    private final JdbcClient jdbc;

    public TestData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Account with initial balance = balance = {@code balance}. type: CASH | BANK | CREDIT_CARD. */
    public long account(long userId, String name, String type, BigDecimal balance) {
        return jdbc.sql("""
                        INSERT INTO accounts (user_id, name, type, initial_balance, balance)
                        VALUES (:userId, :name, :type, :balance, :balance) RETURNING id""")
                .param("userId", userId)
                .param("name", name)
                .param("type", type)
                .param("balance", balance)
                .query(Long.class)
                .single();
    }

    /** Account with zero balance. */
    public long account(long userId, String name, String type) {
        return account(userId, name, type, BigDecimal.ZERO);
    }

    /** category type: INCOME | EXPENSE. */
    public long category(long userId, String name, String type) {
        return jdbc.sql("INSERT INTO categories (user_id, name, type) VALUES (:userId, :name, :type) RETURNING id")
                .param("userId", userId)
                .param("name", name)
                .param("type", type)
                .query(Long.class)
                .single();
    }

    /** INCOME or EXPENSE row. Does not change the account balance. */
    public long transaction(long userId, String type, long accountId, long categoryId,
                            BigDecimal amount, LocalDate date, String description) {
        return jdbc.sql("""
                        INSERT INTO transactions (user_id, type, account_id, category_id, amount, transaction_date, description)
                        VALUES (:userId, :type, :accountId, :categoryId, :amount, :date, :description) RETURNING id""")
                .param("userId", userId)
                .param("type", type)
                .param("accountId", accountId)
                .param("categoryId", categoryId)
                .param("amount", amount)
                .param("date", date)
                .param("description", description)
                .query(Long.class)
                .single();
    }

    /** Shortcut without description. */
    public long transaction(long userId, String type, long accountId, long categoryId,
                            BigDecimal amount, LocalDate date) {
        return transaction(userId, type, accountId, categoryId, amount, date, null);
    }

    /** TRANSFER row (one row, source and destination). Does not change balances. */
    public long transfer(long userId, long sourceAccountId, long destinationAccountId,
                         BigDecimal amount, LocalDate date, String description) {
        return jdbc.sql("""
                        INSERT INTO transactions (user_id, type, account_id, destination_account_id, amount, transaction_date, description)
                        VALUES (:userId, 'TRANSFER', :src, :dst, :amount, :date, :description) RETURNING id""")
                .param("userId", userId)
                .param("src", sourceAccountId)
                .param("dst", destinationAccountId)
                .param("amount", amount)
                .param("date", date)
                .param("description", description)
                .query(Long.class)
                .single();
    }

    /** Budget for a category and month (persisted as the first day of the month). */
    public long budget(long userId, long categoryId, YearMonth month, BigDecimal amount) {
        return jdbc.sql("""
                        INSERT INTO budgets (user_id, category_id, budget_month, amount)
                        VALUES (:userId, :categoryId, :month, :amount) RETURNING id""")
                .param("userId", userId)
                .param("categoryId", categoryId)
                .param("month", month.atDay(1))
                .param("amount", amount)
                .query(Long.class)
                .single();
    }

    public BigDecimal balanceOf(long accountId) {
        return jdbc.sql("SELECT balance FROM accounts WHERE id = :id")
                .param("id", accountId)
                .query(BigDecimal.class)
                .single();
    }

    public long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }
}
