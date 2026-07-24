package com.sakai.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.function.Function;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Issues and validates JSON Web Tokens (HS256). The subject is the user's email.
 * Access tokens are short lived and carry a {@code roles} claim; refresh tokens
 * are long lived. Both carry a {@code type} claim so one cannot be used as the
 * other.
 */
@Service
public class JwtService {

    public enum TokenType {
        ACCESS,
        REFRESH
    }

    private static final String CLAIM_TYPE = "type";
    private static final String CLAIM_ROLES = "roles";

    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-expiration-ms}") long accessExpirationMs,
            @Value("${app.jwt.refresh-expiration-ms}") long refreshExpirationMs) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String generateAccessToken(UserDetails userDetails) {
        String roles = userDetails.getAuthorities().stream()
                .map(Object::toString)
                .reduce((a, b) -> a + "," + b)
                .orElse("");
        return build(userDetails.getUsername(),
                Map.of(CLAIM_ROLES, roles, CLAIM_TYPE, TokenType.ACCESS.name()),
                accessExpirationMs);
    }

    public String generateRefreshToken(UserDetails userDetails) {
        return build(userDetails.getUsername(),
                Map.of(CLAIM_TYPE, TokenType.REFRESH.name()),
                refreshExpirationMs);
    }

    private String build(String subject, Map<String, Object> claims, long ttlMs) {
        Date now = new Date();
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMs))
                .signWith(signingKey)
                .compact();
    }

    public long getAccessExpirationMs() {
        return accessExpirationMs;
    }

    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public boolean isAccessToken(String token) {
        return isType(token, TokenType.ACCESS);
    }

    public boolean isRefreshToken(String token) {
        return isType(token, TokenType.REFRESH);
    }

    /** Valid means: correct signature, not expired, subject matches, and the right token type. */
    public boolean isTokenValid(String token, UserDetails userDetails, TokenType expectedType) {
        try {
            return isType(token, expectedType)
                    && extractUsername(token).equals(userDetails.getUsername())
                    && !isTokenExpired(token);
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isType(String token, TokenType type) {
        try {
            return type.name().equals(extractAllClaims(token).get(CLAIM_TYPE, String.class));
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
