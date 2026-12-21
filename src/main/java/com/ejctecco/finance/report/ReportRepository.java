package com.ejctecco.finance.report;

import com.ejctecco.finance.report.dto.CategoryExpenseResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Read-only aggregate queries. Every query is scoped by user_id and excludes TRANSFER rows. */
@Repository
public class ReportRepository {

    /** Income and expense totals of one month. */
    public record MonthTotals(BigDecimal income, BigDecimal expense) {
    }

    private final JdbcClient jdbc;

    public ReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** EXPENSE totals per category for the month, highest total first. */
    public List<CategoryExpenseResponse> expensesByCategory(long userId, YearMonth month) {
        return jdbc.sql("""
                        SELECT c.id AS category_id, c.name AS category_name, SUM(t.amount) AS total
                        FROM transactions t
                        JOIN categories c ON c.id = t.category_id
                        WHERE t.user_id = :uid
                          AND t.type = 'EXPENSE'
                          AND t.transaction_date >= :start
                          AND t.transaction_date < :end
                        GROUP BY c.id, c.name
                        ORDER BY total DESC, c.name ASC, c.id ASC""")
                .param("uid", userId)
                .param("start", month.atDay(1))
                .param("end", month.plusMonths(1).atDay(1))
                .query((rs, n) -> new CategoryExpenseResponse(
                        rs.getLong("category_id"),
                        rs.getString("category_name"),
                        rs.getBigDecimal("total").setScale(2)))
                .list();
    }

    /** Totals per month (only months that have movements) for the inclusive range. */
    public Map<YearMonth, MonthTotals> monthlyTotals(long userId, YearMonth from, YearMonth to) {
        LocalDate start = from.atDay(1);
        LocalDate end = to.plusMonths(1).atDay(1);
        Map<YearMonth, MonthTotals> result = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT to_char(date_trunc('month', transaction_date), 'YYYY-MM') AS month,
                               COALESCE(SUM(amount) FILTER (WHERE type = 'INCOME'), 0) AS income,
                               COALESCE(SUM(amount) FILTER (WHERE type = 'EXPENSE'), 0) AS expense
                        FROM transactions
                        WHERE user_id = :uid
                          AND type IN ('INCOME', 'EXPENSE')
                          AND transaction_date >= :start
                          AND transaction_date < :end
                        GROUP BY date_trunc('month', transaction_date)
                        ORDER BY date_trunc('month', transaction_date)""")
                .param("uid", userId)
                .param("start", start)
                .param("end", end)
                .query((rs, n) -> {
                    result.put(YearMonth.parse(rs.getString("month")),
                            new MonthTotals(rs.getBigDecimal("income"), rs.getBigDecimal("expense")));
                    return null;
                })
                .list();
        return result;
    }
}
