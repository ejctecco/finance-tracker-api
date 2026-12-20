package com.ejctecco.finance;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** H8 + H9 + H10: editing/deleting movements is reflected in balances, budgets and reports. */
class ReportsAfterChangesIT extends AbstractIntegrationTest {

    private TestUser u;
    private long cash;
    private long bank;
    private long food;
    private long transport;
    private long salary;

    @BeforeEach
    void setUp() {
        u = users.create("u@test.com");
        cash = data.account(u.id(), "Cash", "CASH", new BigDecimal("500.00"));
        bank = data.account(u.id(), "Bank", "BANK", new BigDecimal("500.00"));
        food = data.category(u.id(), "Food", "EXPENSE");
        transport = data.category(u.id(), "Transport", "EXPENSE");
        salary = data.category(u.id(), "Salary", "INCOME");
        data.budget(u.id(), food, YearMonth.of(2026, 3), new BigDecimal("100.00"));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String body) throws Exception {
        req.header(HttpHeaders.AUTHORIZATION, u.bearer());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req);
    }

    private long create(String type, long account, String amount, long category, String date) throws Exception {
        String body = "{\"type\":\"%s\",\"accountId\":%d,\"amount\":%s,\"date\":\"%s\",\"categoryId\":%d}"
                .formatted(type, account, amount, date, category);
        String json = send(post("/api/transactions"), body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    private void assertBalance(long account, String expected) {
        assertThat(data.balanceOf(account)).isEqualByComparingTo(expected);
    }

    @Test
    void editingAmountCategoryAndDateUpdatesBudgetAndReports() throws Exception {
        long tx = create("EXPENSE", cash, "40.00", food, "2026-03-10");
        send(get("/api/budgets?month=2026-03"), null)
                .andExpect(jsonPath("$[0].spent").value(40.0))
                .andExpect(jsonPath("$[0].percentUsed").value(40.0));

        // amount 40 -> 70
        send(put("/api/transactions/" + tx), "{\"amount\":70.00,\"date\":\"2026-03-10\"}").andExpect(status().isOk());
        assertBalance(cash, "430.00");
        send(get("/api/budgets?month=2026-03"), null)
                .andExpect(jsonPath("$[0].spent").value(70.0))
                .andExpect(jsonPath("$[0].remaining").value(30.0));
        send(get("/api/reports/expenses-by-category?month=2026-03"), null)
                .andExpect(jsonPath("$[0].categoryName").value("Food"))
                .andExpect(jsonPath("$[0].total").value(70.0));

        // category Food -> Transport
        send(put("/api/transactions/" + tx),
                "{\"amount\":70.00,\"date\":\"2026-03-10\",\"categoryId\":" + transport + "}").andExpect(status().isOk());
        send(get("/api/budgets?month=2026-03"), null).andExpect(jsonPath("$[0].spent").value(0));
        send(get("/api/reports/expenses-by-category?month=2026-03"), null)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].categoryName").value("Transport"));

        // date March -> April: March empties, April has it
        send(put("/api/transactions/" + tx), "{\"amount\":70.00,\"date\":\"2026-04-02\"}").andExpect(status().isOk());
        send(get("/api/reports/expenses-by-category?month=2026-03"), null).andExpect(jsonPath("$.length()").value(0));
        send(get("/api/reports/monthly-summary?from=2026-03&to=2026-04"), null)
                .andExpect(jsonPath("$[0].expense").value(0))
                .andExpect(jsonPath("$[1].expense").value(70.0))
                .andExpect(jsonPath("$[1].net").value(-70.0));
        assertBalance(cash, "430.00");
    }

    @Test
    void movingExpenseBetweenAccountsAdjustsBothBalances() throws Exception {
        long tx = create("EXPENSE", cash, "40.00", food, "2026-03-10");
        send(put("/api/transactions/" + tx),
                "{\"amount\":40.00,\"date\":\"2026-03-10\",\"accountId\":" + bank + "}").andExpect(status().isOk());
        assertBalance(cash, "500.00");
        assertBalance(bank, "460.00");
    }

    @Test
    void deletingMovementsUpdatesBalancesBudgetAndReports() throws Exception {
        long income = create("INCOME", bank, "100.00", salary, "2026-03-01");
        long expense = create("EXPENSE", cash, "60.00", food, "2026-03-02");
        send(get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null)
                .andExpect(jsonPath("$[0].income").value(100.0))
                .andExpect(jsonPath("$[0].expense").value(60.0))
                .andExpect(jsonPath("$[0].net").value(40.0));

        send(delete("/api/transactions/" + expense), null).andExpect(status().isNoContent());
        assertBalance(cash, "500.00");
        send(get("/api/budgets?month=2026-03"), null)
                .andExpect(jsonPath("$[0].spent").value(0))
                .andExpect(jsonPath("$[0].remaining").value(100.0))
                .andExpect(jsonPath("$[0].percentUsed").value(0));
        send(get("/api/reports/expenses-by-category?month=2026-03"), null).andExpect(jsonPath("$.length()").value(0));

        send(delete("/api/transactions/" + income), null).andExpect(status().isNoContent());
        assertBalance(bank, "500.00");
        send(get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null)
                .andExpect(jsonPath("$[0].income").value(0))
                .andExpect(jsonPath("$[0].net").value(0));
    }

    @Test
    void transfersNeverAppearInReportsEvenAfterEditing() throws Exception {
        String body = "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":50.00,\"date\":\"2026-03-03\"}"
                .formatted(cash, bank);
        long id = objectMapper.readTree(send(post("/api/transfers"), body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
        send(put("/api/transactions/" + id), "{\"amount\":80.00,\"date\":\"2026-03-04\"}").andExpect(status().isOk());
        assertBalance(cash, "420.00");
        assertBalance(bank, "580.00");
        send(get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null)
                .andExpect(jsonPath("$[0].income").value(0))
                .andExpect(jsonPath("$[0].expense").value(0));
        send(get("/api/reports/expenses-by-category?month=2026-03"), null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void changingCategoryToAnotherTypeIs400AndChangesNothing() throws Exception {
        long expense = create("EXPENSE", cash, "40.00", food, "2026-03-10");
        long income = create("INCOME", bank, "40.00", salary, "2026-03-10");
        send(put("/api/transactions/" + expense),
                "{\"amount\":40.00,\"date\":\"2026-03-10\",\"categoryId\":" + salary + "}")
                .andExpect(status().isBadRequest());
        send(put("/api/transactions/" + income),
                "{\"amount\":40.00,\"date\":\"2026-03-10\",\"categoryId\":" + food + "}")
                .andExpect(status().isBadRequest());
        assertBalance(cash, "460.00");
        assertBalance(bank, "540.00");
        send(get("/api/transactions/" + expense), null).andExpect(jsonPath("$.categoryId").value(food));
    }

    @Test
    void deletingIncomeThatLeavesCashNegativeIs422AndChangesNothing() throws Exception {
        long income = create("INCOME", cash, "100.00", salary, "2026-03-01");
        create("EXPENSE", cash, "550.00", food, "2026-03-02"); // cash = 50
        send(delete("/api/transactions/" + income), null).andExpect(status().isUnprocessableEntity());
        assertBalance(cash, "50.00");
        assertThat(data.count("transactions")).isEqualTo(2);
        send(get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null)
                .andExpect(jsonPath("$[0].income").value(100.0))
                .andExpect(jsonPath("$[0].expense").value(550.0));
    }

    @Test
    void futureDatedMovementIsAccepted() throws Exception {
        LocalDate future = LocalDate.now().plusYears(1);
        create("EXPENSE", cash, "10.00", food, future.toString());
        assertBalance(cash, "490.00");
    }
}
