package com.ejctecco.finance.account;

import static org.hamcrest.Matchers.hasSize;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AccountIT extends AbstractIntegrationTest {

    private ResultActions send(MockHttpServletRequestBuilder req, TestUser user, String body) throws Exception {
        req.header(HttpHeaders.AUTHORIZATION, user.bearer());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req);
    }

    private ResultActions create(TestUser user, String body) throws Exception {
        return send(post("/api/accounts"), user, body);
    }

    @Test
    void createReturns201WithDefaultBalanceZero() throws Exception {
        TestUser u = users.create();
        create(u, "{\"name\":\"Wallet\",\"type\":\"CASH\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Wallet"))
                .andExpect(jsonPath("$.type").value("CASH"))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.initialBalance").value(0))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void createWithInitialBalanceSetsBalance() throws Exception {
        TestUser u = users.create();
        create(u, "{\"name\":\"Bank\",\"type\":\"BANK\",\"initialBalance\":150.50}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(150.50))
                .andExpect(jsonPath("$.initialBalance").value(150.50));
    }

    @Test
    void creditCardAllowsNegativeInitialBalance() throws Exception {
        TestUser u = users.create();
        create(u, "{\"name\":\"Visa\",\"type\":\"CREDIT_CARD\",\"initialBalance\":-200}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(-200));
    }

    @Test
    void negativeInitialBalanceOnCashOrBankReturns422() throws Exception {
        TestUser u = users.create();
        create(u, "{\"name\":\"A\",\"type\":\"CASH\",\"initialBalance\":-1}")
                .andExpect(status().isUnprocessableEntity());
        create(u, "{\"name\":\"B\",\"type\":\"BANK\",\"initialBalance\":-1}")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void blankNameReturns400() throws Exception {
        create(users.create(), "{\"name\":\"  \",\"type\":\"CASH\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void missingNameAndInvalidTypeReturn400() throws Exception {
        TestUser u = users.create();
        create(u, "{\"type\":\"CASH\"}").andExpect(status().isBadRequest());
        create(u, "{\"name\":\"X\",\"type\":\"CRYPTO\"}").andExpect(status().isBadRequest());
        create(u, "{\"name\":\"X\"}").andExpect(status().isBadRequest());
    }

    @Test
    void duplicateNameIsCaseInsensitiveAndReturns409() throws Exception {
        TestUser u = users.create();
        create(u, "{\"name\":\"Wallet\",\"type\":\"CASH\"}").andExpect(status().isCreated());
        create(u, "{\"name\":\"wALLET\",\"type\":\"BANK\"}").andExpect(status().isConflict());
    }

    @Test
    void sameNameForDifferentUsersIsAllowed() throws Exception {
        create(users.create(), "{\"name\":\"Wallet\",\"type\":\"CASH\"}").andExpect(status().isCreated());
        create(users.create(), "{\"name\":\"Wallet\",\"type\":\"CASH\"}").andExpect(status().isCreated());
    }

    @Test
    void listReturnsOnlyOwnAccountsOrderedByName() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create();
        data.account(u.id(), "Zeta", "CASH");
        data.account(u.id(), "Alfa", "BANK");
        data.account(other.id(), "Foreign", "CASH");

        send(get("/api/accounts"), u, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("Alfa"))
                .andExpect(jsonPath("$[1].name").value("Zeta"));
    }

    @Test
    void getOwnReturns200() throws Exception {
        TestUser u = users.create();
        long id = data.account(u.id(), "Wallet", "CASH", new BigDecimal("12.00"));
        send(get("/api/accounts/" + id), u, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.balance").value(12.00));
    }

    @Test
    void getForeignOrMissingReturns404() throws Exception {
        TestUser u = users.create();
        long foreign = data.account(users.create().id(), "Foreign", "CASH");
        send(get("/api/accounts/" + foreign), u, null).andExpect(status().isNotFound());
        send(get("/api/accounts/999999"), u, null).andExpect(status().isNotFound());
    }

    @Test
    void putRenamesAndKeepsBalance() throws Exception {
        TestUser u = users.create();
        long id = data.account(u.id(), "Old", "CASH", new BigDecimal("5.00"));
        send(put("/api/accounts/" + id), u, "{\"name\":\"New\",\"balance\":999,\"type\":\"BANK\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New"))
                .andExpect(jsonPath("$.type").value("CASH"))
                .andExpect(jsonPath("$.balance").value(5.00));
    }

    @Test
    void putDuplicateNameReturns409AndBlankReturns400() throws Exception {
        TestUser u = users.create();
        data.account(u.id(), "Taken", "CASH");
        long id = data.account(u.id(), "Mine", "CASH");
        send(put("/api/accounts/" + id), u, "{\"name\":\"TAKEN\"}").andExpect(status().isConflict());
        send(put("/api/accounts/" + id), u, "{\"name\":\"\"}").andExpect(status().isBadRequest());
    }

    @Test
    void putForeignOrMissingReturns404() throws Exception {
        TestUser u = users.create();
        long foreign = data.account(users.create().id(), "Foreign", "CASH");
        send(put("/api/accounts/" + foreign), u, "{\"name\":\"Hacked\"}").andExpect(status().isNotFound());
        send(put("/api/accounts/999999"), u, "{\"name\":\"X\"}").andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns204() throws Exception {
        TestUser u = users.create();
        long id = data.account(u.id(), "Wallet", "CASH");
        send(delete("/api/accounts/" + id), u, null).andExpect(status().isNoContent());
        send(get("/api/accounts/" + id), u, null).andExpect(status().isNotFound());
    }

    @Test
    void deleteWithTransactionsReturns409() throws Exception {
        TestUser u = users.create();
        long id = data.account(u.id(), "Wallet", "CASH", new BigDecimal("100.00"));
        long cat = data.category(u.id(), "Food", "EXPENSE");
        data.transaction(u.id(), "EXPENSE", id, cat, new BigDecimal("10.00"), LocalDate.of(2026, 1, 15));

        send(delete("/api/accounts/" + id), u, null).andExpect(status().isConflict());
        send(get("/api/accounts/" + id), u, null).andExpect(status().isOk());
    }

    @Test
    void deleteForeignOrMissingReturns404() throws Exception {
        TestUser u = users.create();
        long foreign = data.account(users.create().id(), "Foreign", "CASH");
        send(delete("/api/accounts/" + foreign), u, null).andExpect(status().isNotFound());
        send(delete("/api/accounts/999999"), u, null).andExpect(status().isNotFound());
        org.assertj.core.api.Assertions.assertThat(data.count("accounts")).isEqualTo(1);
    }
}
