package com.airtribe.taskmaster.security;

import com.airtribe.taskmaster.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/** Creates and checks HS256 JWTs. */
@Service
public class JwtService {

    private final SecretKey key;
    private final AppProperties.Jwt props;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        this.props = properties.jwt();
        byte[] bytes = Decoders.BASE64.decode(props.secret());
        if (bytes.length < 32) {
            throw new IllegalStateException("taskmaster.jwt.secret must decode to at least 256 bits");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.clock = clock;
    }

    public record IssuedToken(String token, String tokenId, Instant expiresAt) {
    }

    public IssuedToken issue(Long userId, String email) {
        Instant now = clock.instant();
        Instant exp = now.plus(props.ttl());
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .issuer(props.issuer())
                .subject(String.valueOf(userId))
                .claim("email", email)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, jti, exp);
    }

    // checks signature, issuer and expiry, throws JwtException if anything is wrong
    public AuthUser parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(props.issuer())
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (claims.getId() == null || claims.getSubject() == null) {
            throw new JwtException("Token is missing required claims");
        }
        try {
            return new AuthUser(Long.valueOf(claims.getSubject()), claims.get("email", String.class),
                    claims.getId(), claims.getExpiration().toInstant());
        } catch (NumberFormatException e) {
            throw new JwtException("Malformed subject");
        }
    }
}
