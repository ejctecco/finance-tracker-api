package com.ejctecco.finance.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.auth.events.UserRegisteredEvent;
import com.ejctecco.finance.support.AbstractIntegrationTest;
import com.ejctecco.finance.support.TestUsers;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;

@RecordApplicationEvents
class AuthIT extends AbstractIntegrationTest {

    @Autowired
    private ApplicationEvents events;

    private ResultActions postJson(String url, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions register(String email, String password) throws Exception {
        return postJson("/api/auth/register", Map.of("email", email, "password", password));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/auth/login", Map.of("email", email, "password", password));
    }

    @Test
    void registerCreatesUserAndPublishesEvent() throws Exception {
        register("  New.User@Example.COM ", "secret-pass-1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("new.user@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        var row = jdbc.sql("SELECT id, email, password_hash FROM users").query().singleRow();
        assertThat(row.get("email")).isEqualTo("new.user@example.com");
        String hash = (String) row.get("password_hash");
        assertThat(hash).startsWith("$2").isNotEqualTo("secret-pass-1");
        assertThat(passwordEncoder.matches("secret-pass-1", hash)).isTrue();
        assertThat(events.stream(UserRegisteredEvent.class))
                .singleElement()
                .satisfies(e -> assertThat(e.userId()).isEqualTo(((Number) row.get("id")).longValue()));
    }

    @Test
    void registerDuplicateEmailIsCaseInsensitiveConflict() throws Exception {
        register("dup@example.com", "secret-pass-1").andExpect(status().isCreated());

        register(" DUP@Example.com", "other-pass-2")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        assertThat(data.count("users")).isEqualTo(1);
        assertThat(events.stream(UserRegisteredEvent.class).count()).isEqualTo(1);
    }

    @Test
    void registerRejectsInvalidEmail() throws Exception {
        register("not-an-email", "secret-pass-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='email')]").isNotEmpty());
        assertThat(events.stream(UserRegisteredEvent.class).count()).isZero();
    }

    @Test
    void registerRejectsShortPassword() throws Exception {
        register("a@example.com", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
    }

    @Test
    void registerRejectsPasswordLongerThan72() throws Exception {
        register("a@example.com", "x".repeat(73))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
        register("a@example.com", "x".repeat(72)).andExpect(status().isCreated());
    }

    @Test
    void loginWithMultibytePasswordOver72BytesIs401NotServerError() throws Exception {
        register("l@example.com", "secret-pass-1").andExpect(status().isCreated());
        login("l@example.com", "ñ".repeat(40)).andExpect(status().isUnauthorized());
    }

    @Test
    void registerRejectsMultibytePasswordOver72Bytes() throws Exception {
        // 40 chars but 80 bytes in UTF-8
        register("m@example.com", "ñ".repeat(40))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
        // 36 chars = exactly 72 bytes
        register("m@example.com", "ñ".repeat(36)).andExpect(status().isCreated());
    }

    @Test
    void registerRejectsEmptyFields() throws Exception {
        postJson("/api/auth/register", Map.<String, Object>of("email", "", "password", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='email')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
        postJson("/api/auth/register", Map.<String, Object>of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='email')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
    }

    @Test
    void loginReturnsBearerTokenThatOpensProtectedEndpoint() throws Exception {
        users.create("login@example.com", "secret-pass-1");

        String body = login(" Login@Example.com ", "secret-pass-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(jwtService.expiresInSeconds()))
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(body).get("accessToken").asText();
        assertThat(jwtService.parse(token)).isPresent();

        // /api/accounts may not exist in this branch: 404 with a valid token (vs 401 without) proves authentication.
        mockMvc.perform(get("/api/accounts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/accounts").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
    }

    @Test
    void loginFailuresAreIdentical() throws Exception {
        users.create("known@example.com", "secret-pass-1");

        String wrongPassword = login("known@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid credentials"))
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = login("ghost@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid credentials"))
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(unknownEmail)).isEqualTo(objectMapper.readTree(wrongPassword));
    }

    @Test
    void loginRejectsBlankFields() throws Exception {
        postJson("/api/auth/login", Map.<String, Object>of("email", "", "password", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='email')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        TestUsers.TestUser user = users.create();

        mockMvc.perform(get("/api/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + users.expiredTokenFor(user)))
                .andExpect(status().isUnauthorized());
    }
}
