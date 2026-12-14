package com.airtribe.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.airtribe.taskmaster.config.AppProperties;
import io.jsonwebtoken.JwtException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    static final String SECRET = "dGVzdC1vbmx5LXNlY3JldC1mb3ItdGhlLWp1bml0LXN1aXRlLTAxMjM0NTY3ODk=";
    static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    static AppProperties props(String secret) {
        return new AppProperties(new AppProperties.Jwt(secret, Duration.ofHours(1), "taskmaster"),
                new AppProperties.Storage("x"),
                new AppProperties.Notifications(Duration.ofMinutes(1), Duration.ofSeconds(10)));
    }

    @Test
    void issuedTokenRoundTrips() {
        JwtService jwt = new JwtService(props(SECRET), Clock.fixed(NOW, ZoneOffset.UTC));
        JwtService.IssuedToken token = jwt.issue(42L, "a@example.com");
        AuthUser user = jwt.parse(token.token());
        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.email()).isEqualTo("a@example.com");
        assertThat(user.tokenId()).isEqualTo(token.tokenId());
        assertThat(user.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = new JwtService(props(SECRET), Clock.fixed(NOW, ZoneOffset.UTC)).issue(1L, "a@x.io").token();
        JwtService later = new JwtService(props(SECRET), Clock.fixed(NOW.plus(Duration.ofHours(2)), ZoneOffset.UTC));
        assertThatThrownBy(() -> later.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String otherSecret = "YW5vdGhlci1zZWNyZXQtYW5vdGhlci1zZWNyZXQtYW5vdGhlci0xMjM0NQ==";
        String token = new JwtService(props(otherSecret), Clock.fixed(NOW, ZoneOffset.UTC)).issue(1L, "a@x.io").token();
        JwtService jwt = new JwtService(props(SECRET), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> jwt.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretsAreRefusedAtStartup() {
        assertThatThrownBy(() -> new JwtService(props("c2hvcnQ="), Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }
}
