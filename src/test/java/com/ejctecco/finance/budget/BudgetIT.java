package com.ejctecco.finance.budget;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class BudgetIT extends AbstractIntegrationTest {

    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    private ResultActions hPost(TestUser u, String body) throws Exception {
        return mockMvc.perform(post("/api/budgets").header(HttpHeaders.AUTHORIZATION, u.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions hPut(TestUser u, long id, String body) throws Exception {
        return mockMvc.perform(put("/api/budgets/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions hGet(TestUser u, String path) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, u.bearer()));
    }

    private static String body(long categoryId, String month, String amount) {
        return "{\"categoryId\":" + categoryId + ",\"month\":\"" + month + "\",\"amount\":" + amount + "}";
    }

    @Test
    void createReturns201WithSpentCalculations() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000"));
        long food = data.category(u.id(), "Food", "EXPENSE");
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("30.00"), LocalDate.of(2026, 3, 1));
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("20.00"), LocalDate.of(2026, 3, 31));

        hPost(u, body(food, "2026-03", "200.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.categoryId", is((int) food)))
                .andExpect(jsonPath("$.categoryName", is("Food")))
                .andExpect(jsonPath("$.month", is("2026-03")))
                .andExpect(jsonPath("$.amount", is(200.00)))
                .andExpect(jsonPath("$.spent", is(50.00)))
                .andExpect(jsonPath("$.remaining", is(150.00)))
                .andExpect(jsonPath("$.percentUsed", is(25.00)));
        org.assertj.core.api.Assertions.assertThat(
                jdbc.sql("SELECT budget_month FROM budgets").query(LocalDate.class).single())
                .isEqualTo(LocalDate.of(2026, 3, 1));
    }

    @Test
    void listCountsOnlyOwnExpensesOfThatCategoryAndMonth() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create("other@example.com");
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000"));
        long otherAcc = data.account(other.id(), "Cash", "CASH", new BigDecimal("1000"));
        long food = data.category(u.id(), "Food", "EXPENSE");
        long fun = data.category(u.id(), "Fun", "EXPENSE");
        long otherFood = data.category(other.id(), "Food", "EXPENSE");
        // counts
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("40.00"), LocalDate.of(2026, 3, 10));
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("60.33"), LocalDate.of(2026, 3, 11));
        // does not count: other months, INCOME, other category, other user
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("500.00"), LocalDate.of(2026, 2, 28));
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("500.00"), LocalDate.of(2026, 4, 1));
        data.transaction(u.id(), "INCOME", acc, food, new BigDecimal("500.00"), LocalDate.of(2026, 3, 12));
        data.transaction(u.id(), "EXPENSE", acc, fun, new BigDecimal("999.00"), LocalDate.of(2026, 3, 12));
        data.transaction(other.id(), "EXPENSE", otherAcc, otherFood, new BigDecimal("700.00"), LocalDate.of(2026, 3, 12));
        data.budget(u.id(), food, MARCH, new BigDecimal("100.00"));
        data.budget(u.id(), fun, MARCH, new BigDecimal("1000.00"));
        data.budget(u.id(), food, MARCH.plusMonths(1), new BigDecimal("50.00"));
        data.budget(other.id(), otherFood, MARCH, new BigDecimal("50.00"));

        hGet(u, "/api/budgets?month=2026-03")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].categoryName", is("Food")))
                .andExpect(jsonPath("$[0].spent", is(100.33)))
                .andExpect(jsonPath("$[0].remaining", is(-0.33)))
                .andExpect(jsonPath("$[0].percentUsed", is(100.33)))
                .andExpect(jsonPath("$[1].categoryName", is("Fun")))
                .andExpect(jsonPath("$[1].spent", is(999.00)))
                .andExpect(jsonPath("$[1].percentUsed", is(99.90)));
        hGet(u, "/api/budgets?month=2026-05").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void remainingNegativeAndNoSpending() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000"));
        long food = data.category(u.id(), "Food", "EXPENSE");
        long fun = data.category(u.id(), "Fun", "EXPENSE");
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("150.00"), LocalDate.of(2026, 3, 5));
        data.budget(u.id(), food, MARCH, new BigDecimal("100.00"));
        data.budget(u.id(), fun, MARCH, new BigDecimal("100.00"));

        hGet(u, "/api/budgets?month=2026-03")
                .andExpect(jsonPath("$[0].remaining", is(-50.00)))
                .andExpect(jsonPath("$[0].percentUsed", is(150.00)))
                .andExpect(jsonPath("$[1].spent", is(0.00)))
                .andExpect(jsonPath("$[1].remaining", is(100.00)))
                .andExpect(jsonPath("$[1].percentUsed", is(0.00)));
    }

    @Test
    void createWithIncomeCategoryIs400() throws Exception {
        TestUser u = users.create();
        long salary = data.category(u.id(), "Salary", "INCOME");
        hPost(u, body(salary, "2026-03", "10")).andExpect(status().isBadRequest());
    }

    @Test
    void createWithForeignOrMissingCategoryIs404() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create("other@example.com");
        long foreign = data.category(other.id(), "Food", "EXPENSE");
        hPost(u, body(foreign, "2026-03", "10")).andExpect(status().isNotFound());
        hPost(u, body(999999, "2026-03", "10")).andExpect(status().isNotFound());
    }

    @Test
    void duplicateCategoryAndMonthIs409ButOtherMonthOk() throws Exception {
        TestUser u = users.create();
        long food = data.category(u.id(), "Food", "EXPENSE");
        hPost(u, body(food, "2026-03", "10")).andExpect(status().isCreated());
        hPost(u, body(food, "2026-03", "20")).andExpect(status().isConflict());
        hPost(u, body(food, "2026-04", "20")).andExpect(status().isCreated());
    }

    @Test
    void createValidationErrorsAre400() throws Exception {
        TestUser u = users.create();
        long food = data.category(u.id(), "Food", "EXPENSE");
        for (String m : new String[] {"2026-3", "2026-13", "2026-03-01", "March", "202603"}) {
            hPost(u, body(food, m, "10")).andExpect(status().isBadRequest());
        }
        for (String a : new String[] {"0", "-5", "10.001", "null"}) {
            hPost(u, body(food, "2026-03", a)).andExpect(status().isBadRequest());
        }
        hPost(u, "{\"month\":\"2026-03\",\"amount\":10}").andExpect(status().isBadRequest());
        hPost(u, "{\"categoryId\":" + food + ",\"amount\":10}").andExpect(status().isBadRequest());
        org.assertj.core.api.Assertions.assertThat(data.count("budgets")).isZero();
    }

    @Test
    void listRequiresValidMonth() throws Exception {
        TestUser u = users.create();
        hGet(u, "/api/budgets").andExpect(status().isBadRequest());
        hGet(u, "/api/budgets?month=2026-3").andExpect(status().isBadRequest());
        hGet(u, "/api/budgets?month=2026-13").andExpect(status().isBadRequest());
    }

    @Test
    void updateChangesAmountAndRecomputes() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000"));
        long food = data.category(u.id(), "Food", "EXPENSE");
        data.transaction(u.id(), "EXPENSE", acc, food, new BigDecimal("50.00"), LocalDate.of(2026, 3, 5));
        long id = data.budget(u.id(), food, MARCH, new BigDecimal("100.00"));

        hPut(u, id, "{\"amount\":400.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount", is(400.00)))
                .andExpect(jsonPath("$.spent", is(50.00)))
                .andExpect(jsonPath("$.percentUsed", is(12.50)))
                .andExpect(jsonPath("$.month", is("2026-03")));
        hPut(u, id, "{\"amount\":0}").andExpect(status().isBadRequest());
        hPut(u, id, "{\"amount\":1.234}").andExpect(status().isBadRequest());
        hPut(u, id, "{}").andExpect(status().isBadRequest());
        hPut(u, 999999, "{\"amount\":5}").andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns204ThenIs404() throws Exception {
        TestUser u = users.create();
        long food = data.category(u.id(), "Food", "EXPENSE");
        long id = data.budget(u.id(), food, MARCH, new BigDecimal("100.00"));
        mockMvc.perform(delete("/api/budgets/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/budgets/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void foreignBudgetIs404ForUpdateAndDeleteAndNotListed() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create("other@example.com");
        long food = data.category(other.id(), "Food", "EXPENSE");
        long id = data.budget(other.id(), food, MARCH, new BigDecimal("100.00"));
        hPut(u, id, "{\"amount\":5}").andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/budgets/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer()))
                .andExpect(status().isNotFound());
        hGet(u, "/api/budgets?month=2026-03").andExpect(jsonPath("$", hasSize(0)));
        org.assertj.core.api.Assertions.assertThat(data.count("budgets")).isEqualTo(1);
    }

    @Test
    void withoutTokenIs401() throws Exception {
        mockMvc.perform(get("/api/budgets?month=2026-03")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/budgets").contentType(MediaType.APPLICATION_JSON)
                .content(body(1, "2026-03", "10"))).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/budgets/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":5}")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/budgets/1")).andExpect(status().isUnauthorized());
    }
}
