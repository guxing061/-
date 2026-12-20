package com.shopping.security;

import com.shopping.config.JwtProperties;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET =
            "unit-test-secret-that-is-at-least-thirty-two-bytes-long-123456";

    @Test
    void issuerAndParserPreserveUserClaims() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, 30));

        JwtService.IssuedToken issued = jwtService.issueToken(7, "zhangsan", 0);
        AuthenticatedUser parsed = jwtService.parseToken(issued.token());

        assertEquals(7, parsed.userId());
        assertEquals("zhangsan", parsed.username());
        assertEquals(0, parsed.role());
        assertEquals("ROLE_BUYER", parsed.authority());
        assertEquals(1800L, issued.expiresInSeconds());
    }

    @Test
    void adminRoleMapsToAdminAuthority() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, 30));

        JwtService.IssuedToken issued = jwtService.issueToken(3, "admin", 1);
        AuthenticatedUser parsed = jwtService.parseToken(issued.token());

        assertEquals(1, parsed.role());
        assertEquals("ROLE_ADMIN", parsed.authority());
    }

    @Test
    void invalidTokenAndShortSecretAreRejected() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, 30));

        assertThrows(JwtException.class, () -> jwtService.parseToken("not-a-jwt"));
        assertThrows(
                IllegalStateException.class,
                () -> new JwtService(new JwtProperties("too-short", 30))
        );
    }
}

