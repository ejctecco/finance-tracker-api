package com.ejctecco.finance;

import static org.assertj.core.api.Assertions.assertThat;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Whole user journey over a real HTTP connection to the embedded server (no MockMvc). */
class EndToEndFlowIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private String token;

    private record Res(int status, JsonNode body) {
    }

    private Res call(String method, String path, String json) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        JsonNode body = r.body().isBlank() ? null : objectMapper.readTree(r.body());
        return new Res(r.statusCode(), body);
    }

    private static void assertMoney(JsonNode node, String expected) {
        assertThat(node.decimalValue()).isEqualByComparingTo(new BigDecimal(expected));
    }

    private long categoryId(String name, String type) throws Exception {
        Res res = call("GET", "/api/categories?type=" + type, null);
        for (JsonNode c : res.body()) {
            if (c.get("name").asText().equals(name)) {
                return c.get("id").asLong();
            }
        }
        throw new AssertionError("category not found: " + name);
    }

    private long create(String path, String json) throws Exception {
        Res res = call("POST", path, json);
        assertThat(res.status()).as(path + " -> " + res.body()).isEqualTo(201);
        return res.body().get("id").asLong();
    }

    private JsonNode account(long id) throws Exception {
        return call("GET", "/api/accounts/" + id, null).body();
    }

    @Test
    void registerToReportsJourney() throws Exception {
        // register + login
        Res reg = call("POST", "/api/auth/register", "{\"email\":\"Jane@Example.com \",\"password\":\"Password123!\"}");
        assertThat(reg.status()).isEqualTo(201);
        assertThat(reg.body().get("email").asText()).isEqualTo("jane@example.com");
        assertThat(call("GET", "/api/accounts", null).status()).isEqualTo(401);

        Res login = call("POST", "/api/auth/login", "{\"email\":\"jane@example.com\",\"password\":\"Password123!\"}");
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.body().get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(login.body().get("expiresIn").asLong()).isEqualTo(3600);
        token = login.body().get("accessToken").asText();

        // seeded categories
        assertThat(call("GET", "/api/categories?type=EXPENSE", null).body()).hasSize(7);
        assertThat(call("GET", "/api/categories?type=INCOME", null).body()).hasSize(2);
        long food = categoryId("Food", "EXPENSE");
        long transport = categoryId("Transport", "EXPENSE");
        long salary = categoryId("Salary", "INCOME");

        // accounts
        long bank = create("/api/accounts", "{\"name\":\"Bank\",\"type\":\"BANK\"}");
        long cash = create("/api/accounts", "{\"name\":\"Cash\",\"type\":\"CASH\",\"initialBalance\":20.00}");
        assertMoney(account(cash).get("balance"), "20.00");

        // movements
        create("/api/transactions", tx("INCOME", bank, "1000.00", salary, "2026-03-01"));
        create("/api/transactions", tx("EXPENSE", bank, "200.00", food, "2026-03-05"));
        create("/api/transactions", tx("EXPENSE", bank, "30.00", transport, "2026-03-06"));
        long transferId = create("/api/transfers",
                "{\"sourceAccountId\":%d,\"destinationAccountId\":%d,\"amount\":300.00,\"date\":\"2026-03-07\"}"
                        .formatted(bank, cash));
        create("/api/transactions", tx("EXPENSE", cash, "50.00", food, "2026-03-08"));

        // overdraft is refused and changes nothing
        assertThat(call("POST", "/api/transactions", tx("EXPENSE", cash, "9999.00", food, "2026-03-09")).status())
                .isEqualTo(422);

        // balances: bank = 1000-200-30-300 = 470 ; cash = 20+300-50 = 270
        assertMoney(account(bank).get("balance"), "470.00");
        assertMoney(account(cash).get("balance"), "270.00");

        // listing
        Res all = call("GET", "/api/transactions", null);
        assertThat(all.body().get("totalElements").asInt()).isEqualTo(5);
        assertThat(all.body().get("content").get(0).get("date").asText()).isEqualTo("2026-03-08");
        Res cashOnly = call("GET", "/api/transactions?accountId=" + cash, null);
        assertThat(cashOnly.body().get("totalElements").asInt()).isEqualTo(2); // transfer in + expense
        Res transfers = call("GET", "/api/transactions?type=TRANSFER", null);
        assertThat(transfers.body().get("content").get(0).get("id").asLong()).isEqualTo(transferId);

        // budget: Food 2026-03 amount 400 -> spent 250, remaining 150, 62.50%
        long budgetId = create("/api/budgets",
                "{\"categoryId\":%d,\"month\":\"2026-03\",\"amount\":400.00}".formatted(food));
        JsonNode budget = call("GET", "/api/budgets?month=2026-03", null).body().get(0);
        assertThat(budget.get("id").asLong()).isEqualTo(budgetId);
        assertThat(budget.get("categoryName").asText()).isEqualTo("Food");
        assertThat(budget.get("month").asText()).isEqualTo("2026-03");
        assertMoney(budget.get("spent"), "250.00");
        assertMoney(budget.get("remaining"), "150.00");
        assertMoney(budget.get("percentUsed"), "62.50");

        // reports
        JsonNode byCat = call("GET", "/api/reports/expenses-by-category?month=2026-03", null).body();
        assertThat(byCat).hasSize(2);
        assertThat(byCat.get(0).get("categoryName").asText()).isEqualTo("Food");
        assertMoney(byCat.get(0).get("total"), "250.00");
        assertThat(byCat.get(1).get("categoryName").asText()).isEqualTo("Transport");
        assertMoney(byCat.get(1).get("total"), "30.00");

        JsonNode summary = call("GET", "/api/reports/monthly-summary?from=2026-03&to=2026-04", null).body();
        assertThat(summary).hasSize(2);
        assertThat(summary.get(0).get("month").asText()).isEqualTo("2026-03");
        assertMoney(summary.get(0).get("income"), "1000.00");
        assertMoney(summary.get(0).get("expense"), "280.00");
        assertMoney(summary.get(0).get("net"), "720.00");
        assertThat(summary.get(1).get("month").asText()).isEqualTo("2026-04");
        assertMoney(summary.get(1).get("income"), "0");
        assertMoney(summary.get(1).get("expense"), "0");

        // deleting the transfer reverts both accounts
        assertThat(call("DELETE", "/api/transactions/" + transferId, null).status())
                .isEqualTo(422); // cash would go 20-50 = -30 -> refused
        assertMoney(account(cash).get("balance"), "270.00");
    }

    private static String tx(String type, long account, String amount, long category, String date) {
        return "{\"type\":\"%s\",\"accountId\":%d,\"amount\":%s,\"date\":\"%s\",\"categoryId\":%d}"
                .formatted(type, account, amount, date, category);
    }
}
