package com.ejctecco.finance.category;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CategoryIT extends AbstractIntegrationTest {

    private ResultActions hPost(TestUser u, String body) throws Exception {
        return mockMvc.perform(post("/api/categories").header(HttpHeaders.AUTHORIZATION, u.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions hPut(TestUser u, long id, String body) throws Exception {
        return mockMvc.perform(put("/api/categories/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions hGet(TestUser u, String path) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, u.bearer()));
    }

    private ResultActions del(TestUser u, long id) throws Exception {
        return mockMvc.perform(delete("/api/categories/" + id).header(HttpHeaders.AUTHORIZATION, u.bearer()));
    }

    @Test
    void createReturns201() throws Exception {
        TestUser u = users.create();
        hPost(u, "{\"name\":\"Pets\",\"type\":\"EXPENSE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name", is("Pets")))
                .andExpect(jsonPath("$.type", is("EXPENSE")));
    }

    @Test
    void createWithoutTokenIs401() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Pets\",\"type\":\"EXPENSE\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void createValidationErrorsAre400() throws Exception {
        TestUser u = users.create();
        hPost(u, "{\"name\":\"\",\"type\":\"EXPENSE\"}").andExpect(status().isBadRequest());
        hPost(u, "{\"name\":\"X\"}").andExpect(status().isBadRequest());
        hPost(u, "{\"name\":\"X\",\"type\":\"TRANSFER\"}").andExpect(status().isBadRequest());
        hPost(u, "{\"name\":\"" + "a".repeat(101) + "\",\"type\":\"INCOME\"}").andExpect(status().isBadRequest());
    }

    @Test
    void duplicateNameAndTypeIs409CaseInsensitive() throws Exception {
        TestUser u = users.create();
        hPost(u, "{\"name\":\"Pets\",\"type\":\"EXPENSE\"}").andExpect(status().isCreated());
        hPost(u, "{\"name\":\"pETS\",\"type\":\"EXPENSE\"}").andExpect(status().isConflict());
    }

    @Test
    void sameNameWithDifferentTypeIsAllowed() throws Exception {
        TestUser u = users.create();
        hPost(u, "{\"name\":\"Gifts\",\"type\":\"EXPENSE\"}").andExpect(status().isCreated());
        hPost(u, "{\"name\":\"Gifts\",\"type\":\"INCOME\"}").andExpect(status().isCreated());
    }

    @Test
    void sameNameForDifferentUsersIsAllowed() throws Exception {
        TestUser a = users.create();
        TestUser b = users.create();
        hPost(a, "{\"name\":\"Pets\",\"type\":\"EXPENSE\"}").andExpect(status().isCreated());
        hPost(b, "{\"name\":\"Pets\",\"type\":\"EXPENSE\"}").andExpect(status().isCreated());
    }

    @Test
    void listFiltersByTypeOnlyOwnAndSortedByName() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create();
        data.category(u.id(), "b-exp", "EXPENSE");
        data.category(u.id(), "a-exp", "EXPENSE");
        data.category(u.id(), "inc", "INCOME");
        data.category(other.id(), "foreign", "EXPENSE");

        hGet(u, "/api/categories").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].name", is("a-exp")));
        hGet(u, "/api/categories?type=EXPENSE").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].name", is("b-exp")));
        hGet(u, "/api/categories?type=INCOME").andExpect(jsonPath("$", hasSize(1)));
        hGet(u, "/api/categories?type=BOGUS").andExpect(status().isBadRequest());
    }

    @Test
    void getByIdOwnForeignAndMissing() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create();
        long mine = data.category(u.id(), "Mine", "EXPENSE");
        long foreign = data.category(other.id(), "Theirs", "EXPENSE");

        hGet(u, "/api/categories/" + mine).andExpect(status().isOk()).andExpect(jsonPath("$.name", is("Mine")));
        hGet(u, "/api/categories/" + foreign).andExpect(status().isNotFound());
        hGet(u, "/api/categories/999999").andExpect(status().isNotFound());
    }

    @Test
    void renameOk() throws Exception {
        TestUser u = users.create();
        long id = data.category(u.id(), "Old", "EXPENSE");
        hPut(u, id, "{\"name\":\"New\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("New"))).andExpect(jsonPath("$.type", is("EXPENSE")));
    }

    @Test
    void renameCaseOnlyOfItselfIsOk() throws Exception {
        TestUser u = users.create();
        long id = data.category(u.id(), "food", "EXPENSE");
        hPut(u, id, "{\"name\":\"Food\"}").andExpect(status().isOk()).andExpect(jsonPath("$.name", is("Food")));
    }

    @Test
    void renameDuplicateIs409() throws Exception {
        TestUser u = users.create();
        data.category(u.id(), "Taken", "EXPENSE");
        long id = data.category(u.id(), "Other", "EXPENSE");
        hPut(u, id, "{\"name\":\"TAKEN\"}").andExpect(status().isConflict());
    }

    @Test
    void renameInvalidForeignAndMissing() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create();
        long mine = data.category(u.id(), "Mine", "EXPENSE");
        long foreign = data.category(other.id(), "Theirs", "EXPENSE");
        hPut(u, mine, "{\"name\":\" \"}").andExpect(status().isBadRequest());
        hPut(u, foreign, "{\"name\":\"X\"}").andExpect(status().isNotFound());
        hPut(u, 999999, "{\"name\":\"X\"}").andExpect(status().isNotFound());
    }

    @Test
    void deleteUnusedIs204() throws Exception {
        TestUser u = users.create();
        long id = data.category(u.id(), "Tmp", "EXPENSE");
        del(u, id).andExpect(status().isNoContent());
        hGet(u, "/api/categories/" + id).andExpect(status().isNotFound());
    }

    @Test
    void deleteForeignAndMissingIs404() throws Exception {
        TestUser u = users.create();
        TestUser other = users.create();
        long foreign = data.category(other.id(), "Theirs", "EXPENSE");
        del(u, foreign).andExpect(status().isNotFound());
        del(u, 999999).andExpect(status().isNotFound());
        org.assertj.core.api.Assertions.assertThat(data.count("categories")).isEqualTo(1);
    }

    @Test
    void deleteWithTransactionsIs409() throws Exception {
        TestUser u = users.create();
        long cat = data.category(u.id(), "Used", "EXPENSE");
        long acc = data.account(u.id(), "Cash", "CASH", new BigDecimal("100"));
        data.transaction(u.id(), "EXPENSE", acc, cat, new BigDecimal("10"), LocalDate.of(2026, 1, 5));
        del(u, cat).andExpect(status().isConflict());
        hGet(u, "/api/categories/" + cat).andExpect(status().isOk());
    }

    @Test
    void deleteWithBudgetsIs409() throws Exception {
        TestUser u = users.create();
        long cat = data.category(u.id(), "Budgeted", "EXPENSE");
        data.budget(u.id(), cat, YearMonth.of(2026, 1), new BigDecimal("50"));
        del(u, cat).andExpect(status().isConflict());
    }
}
