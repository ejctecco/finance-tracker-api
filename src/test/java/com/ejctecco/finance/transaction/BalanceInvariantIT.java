package com.ejctecco.finance.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** After every step: balance == initial_balance + sum of movements, computed by independent SQL. */
class BalanceInvariantIT extends AbstractIntegrationTest {

    private TestUser u;
    private long a;
    private long b;
    private long c;
    private long food;
    private long salary;

    private ResultActions send(MockHttpServletRequestBuilder req, String body) throws Exception {
        req.header(HttpHeaders.AUTHORIZATION, u.bearer());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(req);
    }

    private long id(ResultActions r) throws Exception {
        return objectMapper.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private String tx(String type, long account, String amount, long category) {
        return "{\"type\":\"%s\",\"accountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\",\"categoryId\":%d}"
                .formatted(type, account, amount, category);
    }

    private String transfer(long src, long dst, String amount) {
        return "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\"}"
                .formatted(src, dst, amount);
    }

    private void assertInvariant(String step) {
        for (long acc : List.of(a, b, c)) {
            BigDecimal expected = jdbc.sql("""
                            SELECT a.initial_balance
                                 + COALESCE((SELECT SUM(amount) FROM transactions WHERE account_id = a.id AND type = 'INCOME'), 0)
                                 - COALESCE((SELECT SUM(amount) FROM transactions WHERE account_id = a.id AND type = 'EXPENSE'), 0)
                                 + COALESCE((SELECT SUM(amount) FROM transactions WHERE destination_account_id = a.id AND type = 'TRANSFER'), 0)
                                 - COALESCE((SELECT SUM(amount) FROM transactions WHERE account_id = a.id AND type = 'TRANSFER'), 0)
                            FROM accounts a WHERE a.id = :id""")
                    .param("id", acc).query(BigDecimal.class).single();
            assertThat(data.balanceOf(acc)).as("%s (account %d)", step, acc).isEqualByComparingTo(expected);
        }
    }

    @Test
    void invariantHoldsAfterEveryStepOfAMixedSequence() throws Exception {
        u = users.create();
        a = data.account(u.id(), "A", "CASH", new BigDecimal("200.00"));
        b = data.account(u.id(), "B", "BANK", new BigDecimal("50.00"));
        c = data.account(u.id(), "C", "CREDIT_CARD", new BigDecimal("-20.00"));
        food = data.category(u.id(), "Food", "EXPENSE");
        salary = data.category(u.id(), "Salary", "INCOME");
        assertInvariant("start");

        long e1 = id(send(post("/api/transactions"), tx("EXPENSE", a, "30.25", food)).andExpect(status().isCreated()));
        assertInvariant("create expense");
        long i1 = id(send(post("/api/transactions"), tx("INCOME", b, "500.00", salary)).andExpect(status().isCreated()));
        assertInvariant("create income");
        long t1 = id(send(post("/api/transfers"), transfer(b, c, "120.10")).andExpect(status().isCreated()));
        assertInvariant("create transfer");
        long t2 = id(send(post("/api/transfers"), transfer(a, b, "10.00")).andExpect(status().isCreated()));
        assertInvariant("create transfer 2");

        send(put("/api/transactions/" + e1), "{\"amount\":80.00,\"date\":\"2026-03-11\"}").andExpect(status().isOk());
        assertInvariant("update expense amount");
        send(put("/api/transactions/" + e1), "{\"amount\":80.00,\"date\":\"2026-03-11\",\"accountId\":" + c + "}")
                .andExpect(status().isOk());
        assertInvariant("move expense to another account");
        send(put("/api/transactions/" + i1), "{\"amount\":300.00,\"date\":\"2026-03-12\"}").andExpect(status().isOk());
        assertInvariant("update income");
        send(put("/api/transactions/" + t1), "{\"amount\":15.55,\"date\":\"2026-03-12\"}").andExpect(status().isOk());
        assertInvariant("update transfer");
        send(put("/api/transactions/" + t1), "{\"amount\":1000.00,\"date\":\"2026-03-12\"}")
                .andExpect(status().isUnprocessableEntity());
        assertInvariant("rejected update");

        send(delete("/api/transactions/" + t2)).andExpect(status().isNoContent());
        assertInvariant("delete transfer");
        send(delete("/api/transactions/" + e1)).andExpect(status().isNoContent());
        assertInvariant("delete expense");
        send(delete("/api/transactions/" + t1)).andExpect(status().isNoContent());
        assertInvariant("delete transfer 1");
        send(delete("/api/transactions/" + i1)).andExpect(status().isNoContent());
        assertInvariant("delete income");

        assertThat(data.count("transactions")).isZero();
        assertThat(data.balanceOf(a)).isEqualByComparingTo("200.00");
        assertThat(data.balanceOf(b)).isEqualByComparingTo("50.00");
        assertThat(data.balanceOf(c)).isEqualByComparingTo("-20.00");
    }

    private ResultActions send(MockHttpServletRequestBuilder req) throws Exception {
        return send(req, null);
    }
}
