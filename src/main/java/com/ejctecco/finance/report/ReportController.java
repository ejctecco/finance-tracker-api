package com.ejctecco.finance.report;

import com.ejctecco.finance.common.security.CurrentUser;
import com.ejctecco.finance.report.dto.CategoryExpenseResponse;
import com.ejctecco.finance.report.dto.MonthlySummaryResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/expenses-by-category")
    public List<CategoryExpenseResponse> expensesByCategory(@RequestParam String month) {
        return service.expensesByCategory(CurrentUser.userId(), month);
    }

    @GetMapping("/monthly-summary")
    public List<MonthlySummaryResponse> monthlySummary(@RequestParam String from, @RequestParam String to) {
        return service.monthlySummary(CurrentUser.userId(), from, to);
    }
}
