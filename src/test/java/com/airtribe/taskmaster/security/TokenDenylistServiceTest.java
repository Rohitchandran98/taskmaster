package com.airtribe.taskmaster.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TokenDenylistServiceTest {

    @Mock RevokedTokenRepository repository;

    @Test
    void revokeStoresJtiUntilTokenExpiry() {
        Instant exp = Instant.parse("2026-01-01T11:00:00Z");
        var service = new TokenDenylistService(repository, Clock.systemUTC());
        when(repository.existsById("jti-1")).thenReturn(false);

        service.revoke(new AuthUser(1L, "a@x.io", "jti-1", exp));

        ArgumentCaptor<RevokedToken> captor = ArgumentCaptor.forClass(RevokedToken.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getJti()).isEqualTo("jti-1");
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(exp);
    }

    @Test
    void revokingTwiceIsIdempotent() {
        var service = new TokenDenylistService(repository, Clock.systemUTC());
        when(repository.existsById("jti-1")).thenReturn(true);
        service.revoke(new AuthUser(1L, "a@x.io", "jti-1", Instant.now()));
        verify(repository, never()).save(any());
    }

    @Test
    void purgeDeletesOnlyExpiredEntries() {
        Instant now = Instant.parse("2026-01-01T12:00:00Z");
        var service = new TokenDenylistService(repository, Clock.fixed(now, ZoneOffset.UTC));
        service.purgeExpired();
        verify(repository).deleteExpired(now);
    }
}
