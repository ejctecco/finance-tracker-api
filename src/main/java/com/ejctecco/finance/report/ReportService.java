package com.ejctecco.finance.report;

import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.common.web.YearMonthParam;
import com.ejctecco.finance.report.ReportRepository.MonthTotals;
import com.ejctecco.finance.report.dto.CategoryExpenseResponse;
import com.ejctecco.finance.report.dto.MonthlySummaryResponse;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    /** Maximum number of months in a monthly-summary range, inclusive of both ends. */
    public static final int MAX_MONTHS = 24;

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final ReportRepository repository;

    public ReportService(ReportRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CategoryExpenseResponse> expensesByCategory(long userId, String month) {
        YearMonth ym = YearMonthParam.parse("month", month);
        return repository.expensesByCategory(userId, ym);
    }

    @Transactional(readOnly = true)
    public List<MonthlySummaryResponse> monthlySummary(long userId, String from, String to) {
        YearMonth start = YearMonthParam.parse("from", from);
        YearMonth end = YearMonthParam.parse("to", to);
        if (start.isAfter(end)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        if (ChronoUnit.MONTHS.between(start, end) + 1 > MAX_MONTHS) {
            throw new BadRequestException("The range must not exceed " + MAX_MONTHS + " months");
        }
        Map<YearMonth, MonthTotals> totals = repository.monthlyTotals(userId, start, end);
        List<MonthlySummaryResponse> result = new ArrayList<>();
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            MonthTotals t = totals.get(m);
            BigDecimal income = t == null ? ZERO : t.income().setScale(2);
            BigDecimal expense = t == null ? ZERO : t.expense().setScale(2);
            result.add(new MonthlySummaryResponse(m.toString(), income, expense, income.subtract(expense)));
        }
        return result;
    }

}
