package com.ejctecco.finance.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ejctecco.finance.common.security.AuthenticatedUser;
import com.ejctecco.finance.config.JwtProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnopqrstuv";
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private JwtService serviceAt(Instant instant, String secret) {
        return new JwtService(new JwtProperties(secret, 60), Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void roundTripReturnsUserIdAndEmail() {
        JwtService service = serviceAt(NOW, SECRET);

        String token = service.generateToken(42L, "ana@example.com");

        assertThat(service.parse(token)).contains(new AuthenticatedUser(42L, "ana@example.com"));
    }

    @Test
    void expiresInSecondsMatchesConfiguration() {
        assertThat(serviceAt(NOW, SECRET).expiresInSeconds()).isEqualTo(3600);
    }

    @Test
    void tokenIsValidJustBeforeExpirationAndInvalidAfter() {
        String token = serviceAt(NOW, SECRET).generateToken(1L, "a@b.com");

        assertThat(serviceAt(NOW.plus(Duration.ofMinutes(59)), SECRET).parse(token)).isPresent();
        assertThat(serviceAt(NOW.plus(Duration.ofMinutes(61)), SECRET).parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String token = serviceAt(NOW, "another-secret-0123456789-abcdefghijklmnopqrstuvw").generateToken(1L, "a@b.com");

        assertThat(serviceAt(NOW, SECRET).parse(token)).isEmpty();
    }

    @Test
    void tamperedAndGarbageTokensAreRejected() {
        JwtService service = serviceAt(NOW, SECRET);
        String token = service.generateToken(1L, "a@b.com");

        assertThat(service.parse(token + "x")).isEmpty();
        assertThat(service.parse("not-a-jwt")).isEmpty();
        assertThat(service.parse("")).isEmpty();
    }

    @Test
    void shortSecretIsRejectedAtConfigurationTime() {
        assertThatThrownBy(() -> new JwtProperties("too-short", 60))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
        assertThatThrownBy(() -> new JwtProperties(null, 60))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
