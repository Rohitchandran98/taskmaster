package com.airtribe.taskmaster.security;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Logout: stores the jti of logged out tokens until they expire. Old rows are deleted every hour. */
@Service
public class TokenDenylistService {

    private static final Logger log = LoggerFactory.getLogger(TokenDenylistService.class);

    private final RevokedTokenRepository repository;
    private final Clock clock;

    public TokenDenylistService(RevokedTokenRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void revoke(AuthUser user) {
        if (!repository.existsById(user.tokenId())) {
            repository.save(new RevokedToken(user.tokenId(), user.expiresAt()));
        }
    }

    @Transactional(readOnly = true)
    public boolean isRevoked(String jti) {
        return repository.existsById(jti);
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    @Transactional
    public void purgeExpired() {
        int removed = repository.deleteExpired(clock.instant());
        if (removed > 0) {
            log.info("Purged {} expired revoked-token entries", removed);
        }
    }
}
