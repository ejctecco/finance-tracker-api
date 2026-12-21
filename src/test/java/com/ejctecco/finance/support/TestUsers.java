package com.ejctecco.finance.support;

import com.ejctecco.finance.auth.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Test helper: creates users by SQL and issues JWTs for them. */
public class TestUsers {

    public static final String DEFAULT_PASSWORD = "Password123!";

    private static final AtomicInteger SEQ = new AtomicInteger();

    /** A persisted user plus a valid access token. */
    public record TestUser(long id, String email, String token) {

        /** Value for the Authorization header: {@code "Bearer <token>"}. */
        public String bearer() {
            return "Bearer " + token;
        }
    }

    private final JdbcClient jdbc;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public TestUsers(JdbcClient jdbc, JwtService jwtService, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    /** Creates a user with a unique email and password {@link #DEFAULT_PASSWORD}. */
    public TestUser create() {
        return create("user" + SEQ.incrementAndGet() + "@example.com");
    }

    /** Creates a user with the given email (stored as given; pass it trimmed/lowercase) and {@link #DEFAULT_PASSWORD}. */
    public TestUser create(String email) {
        return create(email, DEFAULT_PASSWORD);
    }

    public TestUser create(String email, String rawPassword) {
        Long id = jdbc.sql("INSERT INTO users (email, password_hash) VALUES (:email, :hash) RETURNING id")
                .param("email", email)
                .param("hash", passwordEncoder.encode(rawPassword))
                .query(Long.class)
                .single();
        return new TestUser(id, email, tokenFor(id, email));
    }

    /** Valid token for the given user id and email. */
    public String tokenFor(long userId, String email) {
        return jwtService.generateToken(userId, email);
    }

    /** Token that expired one hour ago (signed with the right key). */
    public String expiredTokenFor(TestUser user) {
        Instant longAgo = Instant.now().minus(1, ChronoUnit.DAYS);
        return jwtService.generateToken(user.id(), user.email(), longAgo);
    }
}
