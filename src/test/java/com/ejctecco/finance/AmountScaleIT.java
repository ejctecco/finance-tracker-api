package com.ejctecco.finance;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.math.BigDecimal;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Amounts are always rendered with 2 decimals and never in scientific notation. */
class AmountScaleIT extends AbstractIntegrationTest {

    private ResultActions send(TestUser u, String url, String body) throws Exception {
        return mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, u.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void transactionAmountHasScale2OnCreateAndOnGet() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000.00"));
        long cat = data.category(u.id(), "Food", "EXPENSE");
        String body = "{\"type\":\"EXPENSE\",\"accountId\":%d,\"amount\":%s,\"date\":\"2026-03-10\",\"categoryId\":%d}";

        String created = send(u, "/api/transactions", body.formatted(acc, "10.5", cat))
                .andExpect(status().isCreated())
                .andExpect(content().string(Matchers.containsString("\"amount\":10.50")))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("id").asLong();
        mockMvc.perform(get("/api/transactions/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer()))
                .andExpect(content().string(Matchers.containsString("\"amount\":10.50")));

        send(u, "/api/transactions", body.formatted(acc, "1E+2", cat))
                .andExpect(status().isCreated())
                .andExpect(content().string(Matchers.containsString("\"amount\":100.00")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("E+"))));
    }

    @Test
    void accountBalancesHaveScale2() throws Exception {
        TestUser u = users.create();
        send(u, "/api/accounts", "{\"name\":\"Bank\",\"type\":\"BANK\",\"initialBalance\":1E+2}")
                .andExpect(status().isCreated())
                .andExpect(content().string(Matchers.containsString("\"balance\":100.00")))
                .andExpect(content().string(Matchers.containsString("\"initialBalance\":100.00")));
    }

    @Test
    void budgetWithoutSpendingShowsSpentZeroWithScale2() throws Exception {
        TestUser u = users.create();
        long cat = data.category(u.id(), "Food", "EXPENSE");
        send(u, "/api/budgets", "{\"categoryId\":%d,\"month\":\"2026-03\",\"amount\":50.5}".formatted(cat))
                .andExpect(status().isCreated())
                .andExpect(content().string(Matchers.containsString("\"amount\":50.50")))
                .andExpect(content().string(Matchers.containsString("\"spent\":0.00")))
                .andExpect(content().string(Matchers.containsString("\"remaining\":50.50")));
    }
}
