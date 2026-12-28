package com.auctobid.security;

import com.auctobid.entity.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

    private static final String DEV_FALLBACK_SECRET = "dev-only-auctobid-jwt-secret-key-minimum-32-chars";

    @Value("${auctobid.jwt.secret}")
    private String jwtSecret;

    @Value("${auctobid.jwt.expires-in:7d}")
    private String expiresInRaw;

    @Value("${auctobid.environment:development}")
    private String environment;

    private SecretKey signingKey;
    private long expirationMillis;

    @PostConstruct
    void init() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not configured.");
        }
        if ("production".equalsIgnoreCase(environment)) {
            if (DEV_FALLBACK_SECRET.equals(jwtSecret)) {
                throw new IllegalStateException("JWT_SECRET must be explicitly set in production (dev fallback is not allowed).");
            }
            if (jwtSecret.length() < 32) {
                throw new IllegalStateException("JWT_SECRET must be at least 32 characters long in production.");
            }
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = parseExpirationMillis(expiresInRaw);
    }

    public String generateToken(Long userId, UserRole role) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(expirationMillis);

        return Jwts.builder()
                .claim("id", userId)
                .claim("role", role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Long extractUserId(Claims claims) {
        Number idClaim = claims.get("id", Number.class);
        if (idClaim != null) {
            return idClaim.longValue();
        }
        String subject = claims.getSubject();
        return subject != null ? Long.parseLong(subject) : null;
    }

    private long parseExpirationMillis(String raw) {
        if (raw == null || raw.isBlank()) {
            return Duration.ofDays(7).toMillis();
        }
        String trimmed = raw.trim().toLowerCase();
        if (trimmed.endsWith("d")) {
            return Duration.ofDays(Long.parseLong(trimmed.substring(0, trimmed.length() - 1))).toMillis();
        }
        if (trimmed.endsWith("h")) {
            return Duration.ofHours(Long.parseLong(trimmed.substring(0, trimmed.length() - 1))).toMillis();
        }
        if (trimmed.endsWith("m")) {
            return Duration.ofMinutes(Long.parseLong(trimmed.substring(0, trimmed.length() - 1))).toMillis();
        }
        if (trimmed.endsWith("s")) {
            return Duration.ofSeconds(Long.parseLong(trimmed.substring(0, trimmed.length() - 1))).toMillis();
        }
        return Long.parseLong(trimmed);
    }
}
