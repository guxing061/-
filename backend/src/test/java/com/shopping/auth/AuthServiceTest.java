package com.shopping.auth;

import com.shopping.auth.dto.AuthResponse;
import com.shopping.auth.dto.LoginRequest;
import com.shopping.auth.dto.RegisterRequest;
import com.shopping.common.exception.ApiException;
import com.shopping.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String LEGACY_123456 =
            "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtService jwtService;

    private PasswordService passwordService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordService = new PasswordService(new BCryptPasswordEncoder(4));
        authService = new AuthService(userRepository, passwordService, jwtService);
    }

    @Test
    void legacyLoginUpgradesStoredPasswordToBcrypt() {
        UserAccount legacyUser = new UserAccount(
                1, "zhangsan", LEGACY_123456, "13800000001", 0, LocalDateTime.now()
        );
        when(userRepository.findByUsername("zhangsan")).thenReturn(Optional.of(legacyUser));
        when(jwtService.issueToken(1, "zhangsan", 0))
                .thenReturn(new JwtService.IssuedToken("token", 3600));

        AuthResponse response = authService.login(new LoginRequest("zhangsan", "123456"));

        ArgumentCaptor<String> passwordCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updatePassword(eq(1), passwordCaptor.capture());
        assertTrue(passwordCaptor.getValue().startsWith("$2"));
        assertFalse(passwordService.isLegacySha256(passwordCaptor.getValue()));
        assertTrue(passwordService.matches("123456", passwordCaptor.getValue()));
        assertEquals("token", response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals(0, response.user().role());
    }

    @Test
    void bcryptLoginDoesNotRewritePassword() {
        String bcryptHash = passwordService.encode("secret123");
        UserAccount user = new UserAccount(
                2, "lisi", bcryptHash, null, 0, LocalDateTime.now()
        );
        when(userRepository.findByUsername("lisi")).thenReturn(Optional.of(user));
        when(jwtService.issueToken(2, "lisi", 0))
                .thenReturn(new JwtService.IssuedToken("token", 3600));

        AuthResponse response = authService.login(new LoginRequest("lisi", "secret123"));

        verify(userRepository, never()).updatePassword(anyInt(), anyString());
        assertEquals("lisi", response.user().username());
    }

    @Test
    void wrongPasswordReturnsInvalidCredentials() {
        UserAccount user = new UserAccount(
                1, "zhangsan", LEGACY_123456, null, 0, LocalDateTime.now()
        );
        when(userRepository.findByUsername("zhangsan")).thenReturn(Optional.of(user));

        ApiException exception = assertThrows(
                ApiException.class,
                () -> authService.login(new LoginRequest("zhangsan", "wrong"))
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        assertEquals("INVALID_CREDENTIALS", exception.getCode());
        verify(userRepository, never()).updatePassword(anyInt(), anyString());
    }

    @Test
    void registrationHashesPasswordAndCreatesBuyer() {
        when(userRepository.existsByUsername("newbuyer")).thenReturn(false);
        when(userRepository.insert(eq("newbuyer"), anyString(), isNull(), eq(0))).thenReturn(5);
        when(userRepository.findById(5)).thenAnswer(invocation -> Optional.of(
                new UserAccount(5, "newbuyer", "hash-placeholder", null, 0, LocalDateTime.now())
        ));
        when(jwtService.issueToken(5, "newbuyer", 0))
                .thenReturn(new JwtService.IssuedToken("new-token", 3600));

        AuthResponse response = authService.register(
                new RegisterRequest("newbuyer", "secret123", null)
        );

        ArgumentCaptor<String> passwordCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).insert(eq("newbuyer"), passwordCaptor.capture(), isNull(), eq(0));
        assertTrue(passwordService.matches("secret123", passwordCaptor.getValue()));
        assertEquals("new-token", response.token());
        assertEquals(5, response.user().id());
        assertEquals(0, response.user().role());
    }
}
