package com.whrm.auth;

import com.whrm.users.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Issues and validates HMAC-SHA256 JWT access tokens. */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String DEV_SECRET =
            "whrm-dev-secret-key-must-be-at-least-32bytes!";

    private final SecretKey signingKey;
    private final long accessTokenTtlMs;

    /** Constructor: reads JWT_SECRET from Spring config/env or falls back to dev secret. */
    public JwtService(
            @Value("${whrm.jwt-secret:}") String configuredSecret,
            @Value("${whrm.jwt-access-expiry-seconds:900}") long accessExpirySeconds) {
        String secret = (configuredSecret != null && !configuredSecret.isBlank())
                ? configuredSecret
                : System.getenv("JWT_SECRET");
        if (secret == null || secret.isBlank()) {
            log.warn("JWT_SECRET env var not set — using insecure dev secret. "
                    + "Set JWT_SECRET in production.");
            secret = DEV_SECRET;
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtlMs = accessExpirySeconds * 1000L;
    }

    /** Generate an access token for the given user. */
    public String generateAccessToken(User user) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + accessTokenTtlMs);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiration(exp)
                .signWith(signingKey)
                .compact();
    }

    /**
     * Parse and validate a token; returns claims on success.
     *
     * @throws JwtException if the token is invalid or expired
     */
    public Claims validateToken(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Extract the user UUID from claims. */
    public UUID extractUserId(Claims claims) {
        return UUID.fromString(claims.getSubject());
    }
}
