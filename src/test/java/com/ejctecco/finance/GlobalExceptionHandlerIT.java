package com.ejctecco.finance;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ejctecco.finance.common.error.BadRequestException;
import com.ejctecco.finance.common.error.BusinessRuleException;
import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.NotFoundException;
import com.ejctecco.finance.common.web.PageParams;
import com.ejctecco.finance.support.AbstractIntegrationTest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Import(GlobalExceptionHandlerIT.ThrowingController.class)
class GlobalExceptionHandlerIT extends AbstractIntegrationTest {

    record Payload(@NotBlank String name, @Size(min = 3) String code) {
    }

    @TestConfiguration
    @RestController
    static class ThrowingController {

        @PostMapping("/test-errors/validate")
        void validate(@Valid @RequestBody Payload payload) {
        }

        @GetMapping("/test-errors/not-found")
        void notFound() {
            throw new NotFoundException("Thing not found");
        }

        @GetMapping("/test-errors/conflict")
        void conflict() {
            throw new ConflictException("Thing already exists");
        }

        @GetMapping("/test-errors/rule")
        void rule() {
            throw new BusinessRuleException("Rule broken");
        }

        @GetMapping("/test-errors/bad")
        void bad() {
            throw new BadRequestException("Bad input");
        }

        @GetMapping("/test-errors/boom")
        void boom() {
            throw new IllegalStateException("secret internal detail");
        }

        @GetMapping("/test-errors/optimistic")
        void optimistic() {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Object.class, 1L);
        }

        @GetMapping("/test-errors/pessimistic")
        void pessimistic() {
            throw new org.springframework.dao.CannotAcquireLockException("lock detail");
        }

        @GetMapping("/test-errors/integrity")
        void integrity() {
            throw new org.springframework.dao.DataIntegrityViolationException("constraint ux_secret_name");
        }

        @GetMapping("/test-errors/typed")
        void typed(@RequestParam Long id) {
        }

        @GetMapping("/test-errors/page")
        void page(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
            PageParams.of(page, size);
        }
    }

    private String auth() {
        return users.create().bearer();
    }

    @Test
    void validationErrorsListFields() throws Exception {
        mockMvc.perform(post("/test-errors/validate")
                        .header(HttpHeaders.AUTHORIZATION, auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"code\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field=='name')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='code')]").isNotEmpty());
    }

    @Test
    void malformedBodyIs400() throws Exception {
        mockMvc.perform(post("/test-errors/validate")
                        .header(HttpHeaders.AUTHORIZATION, auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"));
    }

    @Test
    void typeMismatchIs400() throws Exception {
        mockMvc.perform(get("/test-errors/typed").param("id", "abc").header(HttpHeaders.AUTHORIZATION, auth()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'id'"));
    }

    @Test
    void missingParameterIs400() throws Exception {
        mockMvc.perform(get("/test-errors/typed").header(HttpHeaders.AUTHORIZATION, auth()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required parameter 'id' is missing"));
    }

    @Test
    void notFoundConflictRuleAndBadRequestMapToStatuses() throws Exception {
        String auth = auth();
        mockMvc.perform(get("/test-errors/not-found").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Thing not found"))
                .andExpect(jsonPath("$.instance").value("/test-errors/not-found"));
        mockMvc.perform(get("/test-errors/conflict").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));
        mockMvc.perform(get("/test-errors/rule").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
        mockMvc.perform(get("/test-errors/bad").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lockingFailuresMapTo409() throws Exception {
        String auth = auth();
        for (String path : new String[] {"/test-errors/optimistic", "/test-errors/pessimistic"}) {
            mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, auth))
                    .andExpect(status().isConflict())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("Concurrent modification, please retry"));
        }
    }

    @Test
    void untranslatedIntegrityViolationIs409WithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/test-errors/integrity").header(HttpHeaders.AUTHORIZATION, auth()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("ux_secret_name"))));
    }

    @Test
    void unexpectedErrorIs500WithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/test-errors/boom").header(HttpHeaders.AUTHORIZATION, auth()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("secret internal detail"))));
    }

    @Test
    void pageParamsOutOfRangeAre400() throws Exception {
        String auth = auth();
        mockMvc.perform(get("/test-errors/page").param("size", "101").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/test-errors/page").param("size", "0").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/test-errors/page").param("page", "-1").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/test-errors/page").param("size", "100").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());
    }
}
