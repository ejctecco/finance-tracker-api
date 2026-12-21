package com.ejctecco.finance.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers.TestUser;
import java.math.BigDecimal;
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

/** Not @Transactional: every request commits on its own, as in production. */
class AccountBalanceConcurrencyIT extends AbstractIntegrationTest {

    private int call(TestUser u, String url, String body) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url).header(HttpHeaders.AUTHORIZATION, u.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    private List<Integer> runConcurrently(List<Callable<Integer>> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        CountDownLatch ready = new CountDownLatch(jobs.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> job : jobs) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return job.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get(60, TimeUnit.SECONDS)); // a timeout here would mean a deadlock
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentExpensesAndIncomesOnSameAccountKeepExactBalance() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("1000.00"));
        long exp = data.category(u.id(), "Food", "EXPENSE");
        long inc = data.category(u.id(), "Salary", "INCOME");

        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            jobs.add(() -> call(u, "/api/transactions",
                    "{\"type\":\"EXPENSE\",\"accountId\":%d,\"amount\":10.00,\"date\":\"2026-03-10\",\"categoryId\":%d}"
                            .formatted(acc, exp)));
        }
        for (int i = 0; i < 20; i++) {
            jobs.add(() -> call(u, "/api/transactions",
                    "{\"type\":\"INCOME\",\"accountId\":%d,\"amount\":7.50,\"date\":\"2026-03-10\",\"categoryId\":%d}"
                            .formatted(acc, inc)));
        }

        assertThat(runConcurrently(jobs)).allMatch(s -> s == 201);
        // 1000 - 30*10 + 20*7.5 = 850
        assertThat(data.balanceOf(acc)).isEqualByComparingTo("850.00");
        assertThat(data.count("transactions")).isEqualTo(50);
    }

    @Test
    void crossedTransfersDoNotDeadlockAndBalancesAreExact() throws Exception {
        TestUser u = users.create();
        long a = data.account(u.id(), "A", "CASH", new BigDecimal("1000.00"));
        long b = data.account(u.id(), "B", "CASH", new BigDecimal("1000.00"));

        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            jobs.add(() -> call(u, "/api/transfers",
                    "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":10.00,\"date\":\"2026-03-10\"}"
                            .formatted(a, b)));
            jobs.add(() -> call(u, "/api/transfers",
                    "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":3.00,\"date\":\"2026-03-10\"}"
                            .formatted(b, a)));
        }

        assertThat(runConcurrently(jobs)).allMatch(s -> s == 201);
        // A: 1000 - 20*10 + 20*3 = 860; B: 1000 + 200 - 60 = 1140
        assertThat(data.balanceOf(a)).isEqualByComparingTo("860.00");
        assertThat(data.balanceOf(b)).isEqualByComparingTo("1140.00");
        assertThat(data.count("transactions")).isEqualTo(40);
    }

    @Test
    void concurrentOverdraftsNeverGoNegative() throws Exception {
        TestUser u = users.create();
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("100.00"));
        long exp = data.category(u.id(), "Food", "EXPENSE");

        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            jobs.add(() -> call(u, "/api/transactions",
                    "{\"type\":\"EXPENSE\",\"accountId\":%d,\"amount\":30.00,\"date\":\"2026-03-10\",\"categoryId\":%d}"
                            .formatted(acc, exp)));
        }

        List<Integer> statuses = runConcurrently(jobs);
        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(3);
        assertThat(statuses.stream().filter(s -> s == 422).count()).isEqualTo(17);
        assertThat(data.balanceOf(acc)).isEqualByComparingTo("10.00");
        assertThat(data.count("transactions")).isEqualTo(3);
    }
}
