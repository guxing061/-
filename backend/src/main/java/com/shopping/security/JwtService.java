package com.shopping.security;

import com.shopping.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private static final String ISSUER = "shopping-system";

    private final SecretKey signingKey;
    private final long expirationSeconds;

    public JwtService(JwtProperties properties) {
        String secret = properties.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must contain at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationSeconds = Math.multiplyExact(properties.expirationMinutes(), 60L);
    }

    public IssuedToken issueToken(int userId, String username, int role) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expirationSeconds);
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
        return new IssuedToken(token, expirationSeconds);
    }

    public AuthenticatedUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String subject = claims.getSubject();
        String username = claims.get("username", String.class);
        Object roleClaim = claims.get("role");
        if (subject == null || username == null || username.isBlank()
                || !(roleClaim instanceof Number roleNumber)) {
            throw new JwtException("Token is missing required claims");
        }
        int role = roleNumber.intValue();
        if (role != 0 && role != 1) {
            throw new JwtException("Token contains an invalid role");
        }
        try {
            int userId = Integer.parseInt(subject);
            return new AuthenticatedUser(userId, username, role);
        } catch (NumberFormatException exception) {
            throw new JwtException("Token subject is invalid", exception);
        }
    }

    public record IssuedToken(String token, long expiresInSeconds) {
    }
}

