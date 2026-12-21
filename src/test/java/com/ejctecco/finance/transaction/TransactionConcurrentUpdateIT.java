package com.ejctecco.finance.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * Concurrent PUTs on the same transaction that move it between two accounts. A request that
 * finds the transaction already moved after taking its locks must answer 409 (never 500) and
 * leave balances untouched. Not @Transactional: every request commits on its own.
 */
class TransactionConcurrentUpdateIT extends AbstractIntegrationTest {

    @Test
    void concurrentMovesBetweenAccountsAnswer200Or409AndKeepBalancesConsistent() throws Exception {
        TestUser u = users.create();
        long a = data.account(u.id(), "A", "CASH", new BigDecimal("990.00")); // already net of the expense
        long b = data.account(u.id(), "B", "CASH", new BigDecimal("1000.00"));
        long cat = data.category(u.id(), "Food", "EXPENSE");
        long tx = data.transaction(u.id(), "EXPENSE", a, cat, new BigDecimal("10.00"), LocalDate.of(2026, 3, 10));

        int n = 24;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                long target = i % 2 == 0 ? b : a;
                Callable<Integer> job = () -> mockMvc.perform(put("/api/transactions/" + tx)
                                .header(HttpHeaders.AUTHORIZATION, u.bearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":10.00,\"date\":\"2026-03-10\",\"accountId\":%d}".formatted(target)))
                        .andReturn().getResponse().getStatus();
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return job.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            for (Future<Integer> f : futures) {
                statuses.add(f.get(60, TimeUnit.SECONDS)); // a timeout would mean a deadlock
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statuses).isNotEmpty().allMatch(s -> s == 200 || s == 409);
        assertThat(statuses).contains(200);

        long finalAccount = jdbc.sql("SELECT account_id FROM transactions WHERE id = :id")
                .param("id", tx).query(Long.class).single();
        long other = finalAccount == a ? b : a;
        // The expense of 10.00 lives on exactly one account; nothing was created or lost.
        assertThat(data.balanceOf(finalAccount)).isEqualByComparingTo("990.00");
        assertThat(data.balanceOf(other)).isEqualByComparingTo("1000.00");
        assertThat(data.count("transactions")).isEqualTo(1);
    }
}
