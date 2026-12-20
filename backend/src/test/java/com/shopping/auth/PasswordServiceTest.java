package com.shopping.auth;

import com.shopping.common.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordServiceTest {

    private static final String LEGACY_123456 =
            "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";

    private final PasswordService passwordService =
            new PasswordService(new BCryptPasswordEncoder(4));

    @Test
    void bcryptPasswordsMatchAndAreNotLegacy() {
        String hash = passwordService.encode("secret123");

        assertFalse(passwordService.isLegacySha256(hash));
        assertTrue(passwordService.matches("secret123", hash));
        assertFalse(passwordService.matches("secret124", hash));
    }

    @Test
    void legacySha256MatchesOnlyTheCorrectPassword() {
        assertTrue(passwordService.isLegacySha256(LEGACY_123456));
        assertTrue(passwordService.matches("123456", LEGACY_123456.toUpperCase()));
        assertFalse(passwordService.matches("123457", LEGACY_123456));
    }

    @Test
    void malformedHashDoesNotAuthenticate() {
        assertFalse(passwordService.matches("123456", "not-a-hash"));
        assertFalse(passwordService.matches("123456", null));
    }

    @Test
    void registrationRejectsBcryptOverlongPassword() {
        String tooLong = "密".repeat(25);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> passwordService.validateForRegistration(tooLong)
        );
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("VALIDATION_ERROR", exception.getCode());
    }
}

