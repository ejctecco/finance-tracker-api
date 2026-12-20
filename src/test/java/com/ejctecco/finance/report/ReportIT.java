package com.ejctecco.finance.report;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ReportIT extends AbstractIntegrationTest {

    private static final String BY_CAT = "/api/reports/expenses-by-category";
    private static final String SUMMARY = "/api/reports/monthly-summary";

    private com.ejctecco.finance.support.TestUsers.TestUser me;
    private long cash;
    private long bank;
    private long food;
    private long transport;
    private long salary;

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @BeforeEach
    void seed() {
        me = users.create("me@test.com");
        var other = users.create("other@test.com");

        cash = data.account(me.id(), "Cash", "CASH", d("1000"));
        bank = data.account(me.id(), "Bank", "BANK", d("1000"));
        food = data.category(me.id(), "Food", "EXPENSE");
        transport = data.category(me.id(), "Transport", "EXPENSE");
        salary = data.category(me.id(), "Salary", "INCOME");

        // March 2026
        data.transaction(me.id(), "EXPENSE", cash, food, d("10.50"), LocalDate.of(2026, 3, 1));
        data.transaction(me.id(), "EXPENSE", cash, food, d("20.00"), LocalDate.of(2026, 3, 31));
        data.transaction(me.id(), "EXPENSE", bank, transport, d("50.00"), LocalDate.of(2026, 3, 15));
        data.transaction(me.id(), "INCOME", bank, salary, d("500.00"), LocalDate.of(2026, 3, 5));
        // Transfers must never show up
        data.transfer(me.id(), cash, bank, d("999.00"), LocalDate.of(2026, 3, 10), "move");
        // Neighbouring months (boundaries)
        data.transaction(me.id(), "EXPENSE", cash, food, d("7.00"), LocalDate.of(2026, 2, 28));
        data.transaction(me.id(), "EXPENSE", cash, food, d("9.00"), LocalDate.of(2026, 4, 1));
        // May 2026 income only; April has an expense only; Feb has an expense only

        data.transaction(me.id(), "INCOME", bank, salary, d("100.00"), LocalDate.of(2026, 5, 20));

        // Another user's data
        var oCash = data.account(other.id(), "Cash", "CASH", d("1000"));
        var oFood = data.category(other.id(), "Food", "EXPENSE");
        var oSalary = data.category(other.id(), "Salary", "INCOME");
        data.transaction(other.id(), "EXPENSE", oCash, oFood, d("1000.00"), LocalDate.of(2026, 3, 3));
        data.transaction(other.id(), "INCOME", oCash, oSalary, d("5000.00"), LocalDate.of(2026, 3, 3));
    }

    private ResultActions call(String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, me.bearer()));
    }

    @Test
    void expensesByCategoryOrdersByTotalDescAndIgnoresOtherTypesMonthsAndUsers() throws Exception {
        call(BY_CAT + "?month=2026-03")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].categoryId").value(transport))
                .andExpect(jsonPath("$[0].categoryName").value("Transport"))
                .andExpect(jsonPath("$[0].total").value(50.0))
                .andExpect(jsonPath("$[1].categoryId").value(food))
                .andExpect(jsonPath("$[1].total").value(30.5));
    }

    @Test
    void expensesByCategoryOfEmptyMonthReturnsEmptyArray() throws Exception {
        call(BY_CAT + "?month=2025-01")
                .andExpect(status().isOk())
                .andExpect(content().json("[]", true));
    }

    @Test
    void expensesByCategoryRejectsMissingOrMalformedMonth() throws Exception {
        for (String url : new String[] {BY_CAT, BY_CAT + "?month=2026-13", BY_CAT + "?month=2026-3", BY_CAT + "?month=abc"}) {
            call(url).andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void expensesByCategoryRequiresAuthentication() throws Exception {
        mockMvc.perform(get(BY_CAT + "?month=2026-03"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void monthlySummaryFillsEmptyMonthsAndExcludesTransfersAndOtherUsers() throws Exception {
        call(SUMMARY + "?from=2026-02&to=2026-06")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].month").value("2026-02"))
                .andExpect(jsonPath("$[0].income").value(0.0))
                .andExpect(jsonPath("$[0].expense").value(7.0))
                .andExpect(jsonPath("$[0].net").value(-7.0))
                .andExpect(jsonPath("$[1].month").value("2026-03"))
                .andExpect(jsonPath("$[1].income").value(500.0))
                .andExpect(jsonPath("$[1].expense").value(80.5))
                .andExpect(jsonPath("$[1].net").value(419.5))
                .andExpect(jsonPath("$[2].month").value("2026-04"))
                .andExpect(jsonPath("$[2].expense").value(9.0))
                .andExpect(jsonPath("$[3].month").value("2026-05"))
                .andExpect(jsonPath("$[3].income").value(100.0))
                .andExpect(jsonPath("$[3].net").value(100.0))
                .andExpect(jsonPath("$[4].month").value("2026-06"))
                .andExpect(jsonPath("$[4].income").value(0.0))
                .andExpect(jsonPath("$[4].expense").value(0.0))
                .andExpect(jsonPath("$[4].net").value(0.0));
    }

    @Test
    void monthlySummaryOfCompletelyEmptyRangeReturnsZeroedMonths() throws Exception {
        call(SUMMARY + "?from=2020-01&to=2020-02")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].net").value(0.0))
                .andExpect(jsonPath("$[1].month").value("2020-02"));
    }

    @Test
    void monthlySummaryAllows24MonthsAndRejects25() throws Exception {
        call(SUMMARY + "?from=2024-01&to=2025-12")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(24));
        call(SUMMARY + "?from=2024-01&to=2026-01").andExpect(status().isBadRequest());
    }

    @Test
    void monthlySummaryRejectsInvalidParameters() throws Exception {
        for (String url : new String[] {
                SUMMARY,
                SUMMARY + "?from=2026-01",
                SUMMARY + "?to=2026-01",
                SUMMARY + "?from=2026-02&to=2026-01",
                SUMMARY + "?from=2026-1&to=2026-02",
                SUMMARY + "?from=2026-01&to=nope"}) {
            call(url).andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void monthlySummaryRequiresAuthentication() throws Exception {
        mockMvc.perform(get(SUMMARY + "?from=2026-01&to=2026-02")).andExpect(status().isUnauthorized());
    }
}
