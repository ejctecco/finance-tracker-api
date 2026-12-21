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

/** H11: a user can never see or touch another user's data; foreign resources answer 404. */
class TenantIsolationIT extends AbstractIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 3, 10);

    private TestUser a;
    private TestUser b;
    private long aCash;
    private long aBank;
    private long aFood;
    private long aSalary;
    private long aExpenseTx;
    private long aTransferTx;
    private long aBudget;
    private long bCash;
    private long bBank;
    private long bFood;
    private long bSalary;
    private long bExpenseTx;

    @BeforeEach
    void setUp() {
        a = users.create("a@test.com");
        b = users.create("b@test.com");
        aCash = data.account(a.id(), "A Cash", "CASH", new BigDecimal("100.00"));
        aBank = data.account(a.id(), "A Bank", "BANK", new BigDecimal("50.00"));
        aFood = data.category(a.id(), "A Food", "EXPENSE");
        aSalary = data.category(a.id(), "A Salary", "INCOME");
        aExpenseTx = data.transaction(a.id(), "EXPENSE", aCash, aFood, new BigDecimal("10.00"), DATE, "a-expense");
        aTransferTx = data.transfer(a.id(), aCash, aBank, new BigDecimal("5.00"), DATE, "a-transfer");
        aBudget = data.budget(a.id(), aFood, YearMonth.of(2026, 3), new BigDecimal("200.00"));

        bCash = data.account(b.id(), "B Cash", "CASH", new BigDecimal("100.00"));
        bBank = data.account(b.id(), "B Bank", "BANK", new BigDecimal("100.00"));
        bFood = data.category(b.id(), "B Food", "EXPENSE");
        bSalary = data.category(b.id(), "B Salary", "INCOME");
        bExpenseTx = data.transaction(b.id(), "EXPENSE", bCash, bFood, new BigDecimal("7.00"), DATE, "b-expense");
    }

    private ResultActions as(TestUser user, MockHttpServletRequestBuilder req, String body) throws Exception {
        req.header(HttpHeaders.AUTHORIZATION, user.bearer());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req);
    }

    private void assertNotFound(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    private void assertAUntouched() {
        assertThat(data.balanceOf(aCash)).isEqualByComparingTo("100.00");
        assertThat(data.balanceOf(aBank)).isEqualByComparingTo("50.00");
        assertThat(data.count("transactions")).isEqualTo(3);
        assertThat(data.count("budgets")).isEqualTo(1);
        assertThat(data.count("accounts")).isEqualTo(4);
        assertThat(data.count("categories")).isEqualTo(4);
        assertThat(jdbc.sql("SELECT name FROM accounts WHERE id = :id").param("id", aCash)
                .query(String.class).single()).isEqualTo("A Cash");
        assertThat(jdbc.sql("SELECT name FROM categories WHERE id = :id").param("id", aFood)
                .query(String.class).single()).isEqualTo("A Food");
        assertThat(jdbc.sql("SELECT amount FROM budgets WHERE id = :id").param("id", aBudget)
                .query(BigDecimal.class).single()).isEqualByComparingTo("200.00");
        assertThat(jdbc.sql("SELECT amount FROM transactions WHERE id = :id").param("id", aExpenseTx)
                .query(BigDecimal.class).single()).isEqualByComparingTo("10.00");
        assertThat(jdbc.sql("SELECT amount FROM transactions WHERE id = :id").param("id", aTransferTx)
                .query(BigDecimal.class).single()).isEqualByComparingTo("5.00");
    }

    @Test
    void foreignAccountIs404ForGetPutDelete() throws Exception {
        assertNotFound(as(b, get("/api/accounts/" + aCash), null));
        assertNotFound(as(b, put("/api/accounts/" + aCash), "{\"name\":\"hacked\"}"));
        assertNotFound(as(b, delete("/api/accounts/" + aCash), null));
        assertAUntouched();
    }

    @Test
    void foreignCategoryIs404ForGetPutDelete() throws Exception {
        assertNotFound(as(b, get("/api/categories/" + aFood), null));
        assertNotFound(as(b, put("/api/categories/" + aFood), "{\"name\":\"hacked\"}"));
        assertNotFound(as(b, delete("/api/categories/" + aFood), null));
        assertAUntouched();
    }

    @Test
    void foreignTransactionAndTransferAre404ForGetPutDelete() throws Exception {
        String update = "{\"amount\":99.00,\"date\":\"2026-03-11\",\"description\":\"hacked\"}";
        for (long id : new long[] {aExpenseTx, aTransferTx}) {
            assertNotFound(as(b, get("/api/transactions/" + id), null));
            assertNotFound(as(b, put("/api/transactions/" + id), update));
            assertNotFound(as(b, delete("/api/transactions/" + id), null));
        }
        assertAUntouched();
    }

    @Test
    void foreignBudgetIs404ForPutDelete() throws Exception {
        assertNotFound(as(b, put("/api/budgets/" + aBudget), "{\"amount\":1.00}"));
        assertNotFound(as(b, delete("/api/budgets/" + aBudget), null));
        assertAUntouched();
    }

    @Test
    void listingsOfBShowNothingOfA() throws Exception {
        as(b, get("/api/accounts"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.name=='A Cash' || @.name=='A Bank')]").isEmpty());
        as(b, get("/api/categories"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.name=='A Food' || @.name=='A Salary')]").isEmpty());
        as(b, get("/api/transactions?size=100"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bExpenseTx));
        as(b, get("/api/budgets?month=2026-03"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void listingFiltersCannotReachForeignData() throws Exception {
        as(b, get("/api/transactions?accountId=" + aCash), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        as(b, get("/api/transactions?accountId=" + aBank), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        as(b, get("/api/transactions?categoryId=" + aFood), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        as(b, get("/api/categories?type=EXPENSE"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='A Food')]").isEmpty());
    }

    @Test
    void reportsOfBShowNothingOfA() throws Exception {
        as(b, get("/api/reports/expenses-by-category?month=2026-03"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].categoryName").value("B Food"))
                .andExpect(jsonPath("$[0].total").value(7.0));
        as(b, get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].income").value(0))
                .andExpect(jsonPath("$[0].expense").value(7.0))
                .andExpect(jsonPath("$[0].net").value(-7.0));
        // A sees only his own 10.00
        as(a, get("/api/reports/monthly-summary?from=2026-03&to=2026-03"), null)
                .andExpect(jsonPath("$[0].expense").value(10.0));
    }

    @Test
    void cannotCreateTransactionOnForeignAccountOrCategory() throws Exception {
        String foreignAccount = tx("EXPENSE", aCash, "1.00", bFood);
        String foreignCategory = tx("EXPENSE", bCash, "1.00", aFood);
        String foreignIncomeAccount = tx("INCOME", aCash, "1.00", bSalary);
        String foreignIncomeCategory = tx("INCOME", bCash, "1.00", aSalary);
        for (String body : new String[] {foreignAccount, foreignCategory, foreignIncomeAccount, foreignIncomeCategory}) {
            assertNotFound(as(b, post("/api/transactions"), body));
        }
        assertAUntouched();
        assertThat(data.balanceOf(bCash)).isEqualByComparingTo("100.00");
        assertThat(data.count("transactions")).isEqualTo(3);
    }

    @Test
    void cannotCreateTransferWithForeignAccount() throws Exception {
        assertNotFound(as(b, post("/api/transfers"), transfer(aCash, bCash, "1.00")));
        assertNotFound(as(b, post("/api/transfers"), transfer(bCash, aCash, "1.00")));
        assertNotFound(as(b, post("/api/transfers"), transfer(aCash, aBank, "1.00")));
        assertAUntouched();
        assertThat(data.balanceOf(bCash)).isEqualByComparingTo("100.00");
        assertThat(data.count("transactions")).isEqualTo(3);
    }

    @Test
    void cannotCreateBudgetOnForeignCategory() throws Exception {
        assertNotFound(as(b, post("/api/budgets"),
                "{\"categoryId\":%d,\"month\":\"2026-04\",\"amount\":10.00}".formatted(aFood)));
        assertAUntouched();
    }

    @Test
    void cannotMoveOwnTransactionToForeignAccountOrCategory() throws Exception {
        String toForeignAccount = "{\"amount\":7.00,\"date\":\"2026-03-10\",\"accountId\":%d}".formatted(aCash);
        String toForeignCategory = "{\"amount\":7.00,\"date\":\"2026-03-10\",\"categoryId\":%d}".formatted(aFood);
        assertNotFound(as(b, put("/api/transactions/" + bExpenseTx), toForeignAccount));
        assertNotFound(as(b, put("/api/transactions/" + bExpenseTx), toForeignCategory));

        assertAUntouched();
        assertThat(data.balanceOf(bCash)).isEqualByComparingTo("100.00");
        assertThat(jdbc.sql("SELECT account_id FROM transactions WHERE id = :id").param("id", bExpenseTx)
                .query(Long.class).single()).isEqualTo(bCash);
        assertThat(jdbc.sql("SELECT category_id FROM transactions WHERE id = :id").param("id", bExpenseTx)
                .query(Long.class).single()).isEqualTo(bFood);
    }

    @Test
    void ownerStillHasFullAccess() throws Exception {
        as(a, get("/api/accounts/" + aCash), null).andExpect(status().isOk());
        as(a, get("/api/transactions/" + aTransferTx), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("TRANSFER"));
        as(a, get("/api/budgets?month=2026-03"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    private String tx(String type, long account, String amount, long category) {
        return "{\"type\":\"%s\",\"accountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\",\"categoryId\":%d}"
                .formatted(type, account, amount, category);
    }

    private String transfer(long src, long dst, String amount) {
        return "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\"}"
                .formatted(src, dst, amount);
    }
}
