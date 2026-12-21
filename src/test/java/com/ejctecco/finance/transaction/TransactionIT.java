package com.ejctecco.finance.transaction;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class TransactionIT extends AbstractIntegrationTest {

    private TestUser u;
    private TestUser other;
    private long cash;
    private long bank;
    private long card;
    private long otherAccount;
    private long food;
    private long salary;
    private long otherCategory;

    @BeforeEach
    void setUp() {
        u = users.create("u@test.com");
        other = users.create("o@test.com");
        cash = data.account(u.id(), "Cash", "CASH", new BigDecimal("100.00"));
        bank = data.account(u.id(), "Bank", "BANK", new BigDecimal("50.00"));
        card = data.account(u.id(), "Card", "CREDIT_CARD", BigDecimal.ZERO);
        otherAccount = data.account(other.id(), "Theirs", "CASH", new BigDecimal("100.00"));
        food = data.category(u.id(), "Food", "EXPENSE");
        salary = data.category(u.id(), "Salary", "INCOME");
        otherCategory = data.category(other.id(), "Food", "EXPENSE");
    }

    private ResultActions send(MockHttpServletRequestBuilder req, TestUser user, String body) throws Exception {
        if (user != null) {
            req.header(HttpHeaders.AUTHORIZATION, user.bearer());
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req);
    }

    private String tx(String type, long account, String amount, long category) {
        return "{\"type\":\"%s\",\"accountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\",\"categoryId\":%d,\"description\":\"d\"}"
                .formatted(type, account, amount, category);
    }

    private String transferBody(long src, long dst, String amount) {
        return "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\"}"
                .formatted(src, dst, amount);
    }

    private long createTx(String body) throws Exception {
        String json = send(post("/api/transactions"), u, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    private long createTransfer(long src, long dst, String amount) throws Exception {
        String json = send(post("/api/transfers"), u, transferBody(src, dst, amount)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    private void assertBalance(long account, String expected) {
        assertThat(data.balanceOf(account)).isEqualByComparingTo(expected);
    }

    // ---- create ----

    @Test
    void createExpenseReturns201AndUpdatesBalance() throws Exception {
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "30.00", food))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.accountId").value(cash))
                .andExpect(jsonPath("$.destinationAccountId").doesNotExist())
                .andExpect(jsonPath("$.categoryId").value(food))
                .andExpect(jsonPath("$.categoryName").value("Food"))
                .andExpect(jsonPath("$.amount").value(30.00))
                .andExpect(jsonPath("$.date").value("2026-03-10"))
                .andExpect(jsonPath("$.description").value("d"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        assertBalance(cash, "70.00");
    }

    @Test
    void createIncomeAddsToBalance() throws Exception {
        send(post("/api/transactions"), u, tx("INCOME", cash, "25.50", salary)).andExpect(status().isCreated());
        assertBalance(cash, "125.50");
    }

    @Test
    void createValidationErrorsReturn400() throws Exception {
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "0", food)).andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "-5", food)).andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "1.005", food)).andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, "{}").andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, tx("TRANSFER", cash, "5", food)).andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "5", salary)).andExpect(status().isBadRequest());
        send(post("/api/transactions"), u, tx("INCOME", cash, "5", food)).andExpect(status().isBadRequest());
        assertThat(data.count("transactions")).isZero();
        assertBalance(cash, "100.00");
    }

    @Test
    void createWithForeignOrMissingResourcesReturns404() throws Exception {
        send(post("/api/transactions"), u, tx("EXPENSE", otherAccount, "5", food)).andExpect(status().isNotFound());
        send(post("/api/transactions"), u, tx("EXPENSE", 99999, "5", food)).andExpect(status().isNotFound());
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "5", otherCategory)).andExpect(status().isNotFound());
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "5", 99999)).andExpect(status().isNotFound());
        assertBalance(otherAccount, "100.00");
        assertThat(data.count("transactions")).isZero();
    }

    @Test
    void overdraftOnCashReturns422AndChangesNothing() throws Exception {
        send(post("/api/transactions"), u, tx("EXPENSE", cash, "100.01", food))
                .andExpect(status().isUnprocessableEntity());
        assertBalance(cash, "100.00");
        assertThat(data.count("transactions")).isZero();
    }

    @Test
    void creditCardMayGoNegative() throws Exception {
        send(post("/api/transactions"), u, tx("EXPENSE", card, "40.00", food)).andExpect(status().isCreated());
        assertBalance(card, "-40.00");
    }

    @Test
    void withoutTokenReturns401() throws Exception {
        send(post("/api/transactions"), null, tx("EXPENSE", cash, "5", food)).andExpect(status().isUnauthorized());
        send(post("/api/transfers"), null, transferBody(cash, bank, "5")).andExpect(status().isUnauthorized());
        send(get("/api/transactions/1"), null, null).andExpect(status().isUnauthorized());
        send(put("/api/transactions/1"), null, "{}").andExpect(status().isUnauthorized());
        send(delete("/api/transactions/1"), null, null).andExpect(status().isUnauthorized());
    }

    // ---- transfers ----

    @Test
    void transferMovesMoneyAndReturns201() throws Exception {
        send(post("/api/transfers"), u, transferBody(cash, bank, "40.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.accountId").value(cash))
                .andExpect(jsonPath("$.destinationAccountId").value(bank))
                .andExpect(jsonPath("$.categoryId").doesNotExist())
                .andExpect(jsonPath("$.categoryName").doesNotExist());
        assertBalance(cash, "60.00");
        assertBalance(bank, "90.00");
        assertThat(data.count("transactions")).isEqualTo(1);
    }

    @Test
    void transferErrors() throws Exception {
        send(post("/api/transfers"), u, transferBody(cash, cash, "5")).andExpect(status().isBadRequest());
        send(post("/api/transfers"), u, transferBody(cash, bank, "0")).andExpect(status().isBadRequest());
        send(post("/api/transfers"), u, transferBody(cash, otherAccount, "5")).andExpect(status().isNotFound());
        send(post("/api/transfers"), u, transferBody(otherAccount, cash, "5")).andExpect(status().isNotFound());
        send(post("/api/transfers"), u, transferBody(cash, bank, "100.01")).andExpect(status().isUnprocessableEntity());
        assertBalance(cash, "100.00");
        assertBalance(bank, "50.00");
        assertBalance(otherAccount, "100.00");
        assertThat(data.count("transactions")).isZero();
    }

    // ---- get ----

    @Test
    void getReturnsOwnAnd404ForForeign() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "10", food));
        send(get("/api/transactions/" + id), u, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.categoryName").value("Food"));
        send(get("/api/transactions/" + id), other, null).andExpect(status().isNotFound());
        send(get("/api/transactions/99999"), u, null).andExpect(status().isNotFound());
    }

    // ---- update ----

    @Test
    void updateChangesAmountAccountAndDate() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        assertBalance(cash, "70.00");

        send(put("/api/transactions/" + id), u,
                "{\"amount\":45.00,\"date\":\"2026-04-01\",\"accountId\":%d,\"description\":\"new\"}".formatted(bank))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(bank))
                .andExpect(jsonPath("$.amount").value(45.00))
                .andExpect(jsonPath("$.date").value("2026-04-01"))
                .andExpect(jsonPath("$.description").value("new"));
        assertBalance(cash, "100.00");
        assertBalance(bank, "5.00");
    }

    @Test
    void updateOnlyAmountKeepsAccountAndCategory() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        send(put("/api/transactions/" + id), u, "{\"type\":\"EXPENSE\",\"amount\":10.00,\"date\":\"2026-03-10\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(cash))
                .andExpect(jsonPath("$.categoryId").value(food))
                .andExpect(jsonPath("$.categoryName").value("Food"));
        assertBalance(cash, "90.00");
    }

    @Test
    void updateCanChangeCategory() throws Exception {
        long other2 = data.category(u.id(), "Transport", "EXPENSE");
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        send(put("/api/transactions/" + id), u,
                "{\"amount\":30.00,\"date\":\"2026-03-10\",\"categoryId\":%d}".formatted(other2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Transport"));
        assertBalance(cash, "70.00");
    }

    @Test
    void updateErrors() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        String base = "\"amount\":10.00,\"date\":\"2026-03-10\"";
        send(put("/api/transactions/" + id), u, "{\"type\":\"INCOME\"," + base + "}").andExpect(status().isBadRequest());
        send(put("/api/transactions/" + id), u, "{\"amount\":0,\"date\":\"2026-03-10\"}").andExpect(status().isBadRequest());
        send(put("/api/transactions/" + id), u, "{\"amount\":1.234,\"date\":\"2026-03-10\"}").andExpect(status().isBadRequest());
        send(put("/api/transactions/" + id), u, "{" + base + ",\"categoryId\":" + salary + "}").andExpect(status().isBadRequest());
        send(put("/api/transactions/" + id), u, "{" + base + ",\"categoryId\":" + otherCategory + "}").andExpect(status().isNotFound());
        send(put("/api/transactions/" + id), u, "{" + base + ",\"accountId\":" + otherAccount + "}").andExpect(status().isNotFound());
        send(put("/api/transactions/99999"), u, "{" + base + "}").andExpect(status().isNotFound());
        send(put("/api/transactions/" + id), other, "{" + base + "}").andExpect(status().isNotFound());
        assertBalance(cash, "70.00");
        assertBalance(otherAccount, "100.00");
    }

    @Test
    void updateOverdraftReturns422AndKeepsState() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        send(put("/api/transactions/" + id), u, "{\"amount\":100.01,\"date\":\"2026-03-10\"}")
                .andExpect(status().isUnprocessableEntity());
        assertBalance(cash, "70.00");
        assertThat(data.count("transactions")).isEqualTo(1);
        send(get("/api/transactions/" + id), u, null).andExpect(jsonPath("$.amount").value(30.00));
    }

    @Test
    void updatingIncomeBelowSpentBalanceReturns422() throws Exception {
        long id = createTx(tx("INCOME", bank, "100.00", salary));
        createTx(tx("EXPENSE", bank, "140.00", food));
        assertBalance(bank, "10.00");
        send(put("/api/transactions/" + id), u, "{\"amount\":50.00,\"date\":\"2026-03-10\"}")
                .andExpect(status().isUnprocessableEntity());
        assertBalance(bank, "10.00");
    }

    @Test
    void updateTransferChangesAmountOnly() throws Exception {
        long id = createTransfer(cash, bank, "40.00");
        send(put("/api/transactions/" + id), u, "{\"amount\":60.00,\"date\":\"2026-05-01\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.amount").value(60.00));
        assertBalance(cash, "40.00");
        assertBalance(bank, "110.00");
    }

    @Test
    void updateTransferRejectsCategoryAndAccount() throws Exception {
        long id = createTransfer(cash, bank, "40.00");
        String base = "\"amount\":10.00,\"date\":\"2026-03-10\"";
        send(put("/api/transactions/" + id), u, "{" + base + ",\"categoryId\":" + food + "}").andExpect(status().isBadRequest());
        send(put("/api/transactions/" + id), u, "{" + base + ",\"accountId\":" + card + "}").andExpect(status().isBadRequest());
        assertBalance(cash, "60.00");
    }

    @Test
    void updateTransferOverdraftReturns422() throws Exception {
        long id = createTransfer(cash, bank, "40.00");
        send(put("/api/transactions/" + id), u, "{\"amount\":100.01,\"date\":\"2026-03-10\"}")
                .andExpect(status().isUnprocessableEntity());
        assertBalance(cash, "60.00");
        assertBalance(bank, "90.00");
    }

    // ---- delete ----

    @Test
    void deleteExpenseRevertsBalance() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        send(delete("/api/transactions/" + id), u, null).andExpect(status().isNoContent());
        assertBalance(cash, "100.00");
        assertThat(data.count("transactions")).isZero();
        send(get("/api/transactions/" + id), u, null).andExpect(status().isNotFound());
    }

    @Test
    void deleteTransferRevertsBothAccounts() throws Exception {
        long id = createTransfer(cash, bank, "40.00");
        send(delete("/api/transactions/" + id), u, null).andExpect(status().isNoContent());
        assertBalance(cash, "100.00");
        assertBalance(bank, "50.00");
    }

    @Test
    void deleteIncomeThatWasSpentReturns422() throws Exception {
        long id = createTx(tx("INCOME", bank, "100.00", salary));
        createTx(tx("EXPENSE", bank, "140.00", food));
        send(delete("/api/transactions/" + id), u, null).andExpect(status().isUnprocessableEntity());
        assertBalance(bank, "10.00");
        assertThat(data.count("transactions")).isEqualTo(2);
    }

    @Test
    void deleteForeignOrMissingReturns404() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "30.00", food));
        send(delete("/api/transactions/" + id), other, null).andExpect(status().isNotFound());
        send(delete("/api/transactions/99999"), u, null).andExpect(status().isNotFound());
        assertBalance(cash, "70.00");
    }

    @Test
    void dateIsStoredAsGiven() throws Exception {
        long id = createTx(tx("EXPENSE", cash, "1", food));
        LocalDate stored = jdbc.sql("SELECT transaction_date FROM transactions WHERE id = :id")
                .param("id", id).query(LocalDate.class).single();
        assertThat(stored).isEqualTo(LocalDate.of(2026, 3, 10));
    }
}
