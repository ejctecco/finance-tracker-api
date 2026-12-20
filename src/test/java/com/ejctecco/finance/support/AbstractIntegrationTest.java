package com.ejctecco.finance.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import com.ejctecco.finance.auth.JwtService;

/**
 * Base class for integration tests (*IT). One PostgreSQL container is shared by the whole JVM
 * (singleton pattern) and every table is truncated before each test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    /** Creates users and JWTs directly (no HTTP). Initialized per test. */
    protected TestUsers users;

    /** Inserts accounts, categories, transactions and budgets directly by SQL. */
    protected TestData data;

    @BeforeEach
    void resetDatabase() {
        jdbc.sql("TRUNCATE TABLE budgets, transactions, categories, accounts, users RESTART IDENTITY CASCADE")
                .update();
        users = new TestUsers(jdbc, jwtService, passwordEncoder);
        data = new TestData(jdbc);
    }
}
