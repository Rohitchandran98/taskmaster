package com.airtribe.taskmaster.security;

import java.time.Instant;

// Logged-in user, built from the JWT on each request. tokenId (jti) is used for logout.
public record AuthUser(Long id, String email, String tokenId, Instant expiresAt) {
}
