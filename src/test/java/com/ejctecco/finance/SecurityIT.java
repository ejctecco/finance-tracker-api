package com.ejctecco.finance;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class SecurityIT extends AbstractIntegrationTest {

    private static final String PROTECTED = "/api/accounts";

    private void assertUnauthorizedProblem(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value(PROTECTED));
    }

    @Test
    void withoutTokenReturns401ProblemDetail() throws Exception {
        assertUnauthorizedProblem(mockMvc.perform(get(PROTECTED)));
    }

    @Test
    void invalidTokenReturns401ProblemDetail() throws Exception {
        assertUnauthorizedProblem(mockMvc.perform(get(PROTECTED)
                .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt")));
    }

    @Test
    void tokenSignedWithAnotherKeyReturns401() throws Exception {
        assertUnauthorizedProblem(mockMvc.perform(get(PROTECTED)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + users.create().token() + "tampered")));
    }

    @Test
    void expiredTokenReturns401ProblemDetail() throws Exception {
        var user = users.create();

        assertUnauthorizedProblem(mockMvc.perform(get(PROTECTED)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + users.expiredTokenFor(user))));
    }

    @Test
    void validTokenPassesAuthentication() throws Exception {
        var user = users.create();

        // No controller is mapped at this path yet: getting a 404 (not 401) proves authentication succeeded.
        mockMvc.perform(get("/api/does-not-exist").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiDocsArePublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }

    @Test
    void swaggerUiIsPublic() throws Exception {
        // 200 or a redirect to /swagger-ui/index.html, never 401.
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }
}
