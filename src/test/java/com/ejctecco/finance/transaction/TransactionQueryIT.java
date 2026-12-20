package com.ejctecco.finance.transaction;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

class TransactionQueryIT extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory emf;

    private static final BigDecimal TEN = new BigDecimal("10.00");

    private ResultActions list(TestUser u, String query) throws Exception {
        return mockMvc.perform(get("/api/transactions" + query).header(HttpHeaders.AUTHORIZATION, u.bearer()));
    }

    private static int i(long v) {
        return (int) v;
    }

    @Test
    void withoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/transactions")).andExpect(status().isUnauthorized());
    }

    @Test
    void emptyListUsesDefaults() throws Exception {
        TestUser u = users.create();
        list(u, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page", is(0)))
                .andExpect(jsonPath("$.size", is(20)))
                .andExpect(jsonPath("$.totalElements", is(0)));
    }

    @Test
    void ordersByDateDescThenIdDescAndReturnsCategoryName() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long oldest = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, 1));
        long tieA = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 2, 1));
        long tieB = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 2, 1));
        long newest = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 3, 1));

        list(u, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(i(newest), i(tieB), i(tieA), i(oldest))))
                .andExpect(jsonPath("$.content[0].categoryName", is("Food")))
                .andExpect(jsonPath("$.content[0].accountId", is(i(acc))))
                .andExpect(jsonPath("$.totalElements", is(4)));
    }

    @Test
    void paginationAndTotals() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        for (int d = 1; d <= 5; d++) {
            data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, d));
        }
        list(u, "?page=0&size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", is(5)))
                .andExpect(jsonPath("$.totalPages", is(3)))
                .andExpect(jsonPath("$.content[0].date", is("2026-01-05")));
        list(u, "?page=2&size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page", is(2)))
                .andExpect(jsonPath("$.content[0].date", is("2026-01-01")));
    }

    @Test
    void filtersByCategory() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long fun = data.category(u.id(), "Fun", "EXPENSE");
        long a = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, 1));
        data.transaction(u.id(), "EXPENSE", acc, fun, TEN, LocalDate.of(2026, 1, 2));
        list(u, "?categoryId=" + food).andExpect(jsonPath("$.content[*].id", contains(i(a))));
    }

    @Test
    void filtersByType() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        long acc2 = data.account(u.id(), "Bank", "BANK");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long sal = data.category(u.id(), "Salary", "INCOME");
        long exp = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, 1));
        long inc = data.transaction(u.id(), "INCOME", acc, sal, TEN, LocalDate.of(2026, 1, 2));
        long tr = data.transfer(u.id(), acc, acc2, TEN, LocalDate.of(2026, 1, 3), null);
        list(u, "?type=EXPENSE").andExpect(jsonPath("$.content[*].id", contains(i(exp))));
        list(u, "?type=INCOME").andExpect(jsonPath("$.content[*].id", contains(i(inc))));
        list(u, "?type=TRANSFER").andExpect(jsonPath("$.content[*].id", contains(i(tr))))
                .andExpect(jsonPath("$.content[0].categoryName").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.content[0].destinationAccountId", is(i(acc2))));
    }

    @Test
    void filtersByDateRangeInclusive() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, 31));
        long a = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 2, 1));
        long b = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 2, 28));
        data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 3, 1));
        list(u, "?from=2026-02-01&to=2026-02-28").andExpect(jsonPath("$.content[*].id", contains(i(b), i(a))));
        list(u, "?from=2026-02-28").andExpect(jsonPath("$.content", hasSize(2)));
        list(u, "?to=2026-02-01").andExpect(jsonPath("$.content", hasSize(2)));
        list(u, "?from=2026-02-01&to=2026-02-01").andExpect(jsonPath("$.content[*].id", contains(i(a))));
    }

    @Test
    void accountFilterMatchesSourceAndDestination() throws Exception {
        TestUser u = users.create();
        long a = data.account(u.id(), "A", "CASH");
        long b = data.account(u.id(), "B", "CASH");
        long c = data.account(u.id(), "C", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long own = data.transaction(u.id(), "EXPENSE", a, food, TEN, LocalDate.of(2026, 1, 1));
        long out = data.transfer(u.id(), a, b, TEN, LocalDate.of(2026, 1, 2), null);
        long in = data.transfer(u.id(), c, a, TEN, LocalDate.of(2026, 1, 3), null);
        long other = data.transfer(u.id(), b, c, TEN, LocalDate.of(2026, 1, 4), null);
        list(u, "?accountId=" + a).andExpect(jsonPath("$.content[*].id", contains(i(in), i(out), i(own))))
                .andExpect(jsonPath("$.totalElements", is(3)));
        list(u, "?accountId=" + b).andExpect(jsonPath("$.content[*].id", contains(i(other), i(out))));
    }

    @Test
    void combinedFilters() throws Exception {
        TestUser u = users.create();
        long a = data.account(u.id(), "A", "CASH");
        long b = data.account(u.id(), "B", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long fun = data.category(u.id(), "Fun", "EXPENSE");
        long hit = data.transaction(u.id(), "EXPENSE", a, food, TEN, LocalDate.of(2026, 2, 10));
        data.transaction(u.id(), "EXPENSE", b, food, TEN, LocalDate.of(2026, 2, 10));
        data.transaction(u.id(), "EXPENSE", a, fun, TEN, LocalDate.of(2026, 2, 10));
        data.transaction(u.id(), "EXPENSE", a, food, TEN, LocalDate.of(2026, 3, 10));
        data.transfer(u.id(), a, b, TEN, LocalDate.of(2026, 2, 10), null);
        list(u, "?accountId=" + a + "&categoryId=" + food + "&type=EXPENSE&from=2026-02-01&to=2026-02-28&size=5")
                .andExpect(jsonPath("$.content[*].id", contains(i(hit))))
                .andExpect(jsonPath("$.totalElements", is(1)));
    }

    @Test
    void otherUsersDataNeverAppears() throws Exception {
        TestUser u = users.create("a@example.com");
        TestUser v = users.create("b@example.com");
        long acc = data.account(u.id(), "Cash", "CASH");
        long food = data.category(u.id(), "Food", "EXPENSE");
        long vacc = data.account(v.id(), "Cash", "CASH");
        long vfood = data.category(v.id(), "Food", "EXPENSE");
        data.transaction(v.id(), "EXPENSE", vacc, vfood, TEN, LocalDate.of(2026, 1, 1));
        long mine = data.transaction(u.id(), "EXPENSE", acc, food, TEN, LocalDate.of(2026, 1, 1));
        list(u, "").andExpect(jsonPath("$.content[*].id", contains(i(mine))));
        list(u, "?accountId=" + vacc).andExpect(jsonPath("$.content", hasSize(0)));
        list(u, "?categoryId=" + vfood).andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void invalidParametersReturn400() throws Exception {
        TestUser u = users.create();
        for (String q : new String[] {"?type=FOO", "?from=2026-03-01&to=2026-02-01", "?from=nope",
                "?size=101", "?size=0", "?size=-1", "?page=-1", "?accountId=abc"}) {
            list(u, q).andExpect(status().isBadRequest());
        }
        list(u, "?size=100").andExpect(status().isOk());
    }

    @Test
    void listingDoesNotTriggerNPlusOne() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH");
        for (int n = 0; n < 5; n++) {
            long cat = data.category(u.id(), "Cat" + n, "EXPENSE");
            data.transaction(u.id(), "EXPENSE", acc, cat, TEN, LocalDate.of(2026, 1, 1 + n));
        }
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            stats.clear();
            list(u, "").andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(5)));
            // one select for the page (category fetch-joined) + one count
            assertTrue(stats.getPrepareStatementCount() <= 2,
                    "statements: " + stats.getPrepareStatementCount());
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }
}
