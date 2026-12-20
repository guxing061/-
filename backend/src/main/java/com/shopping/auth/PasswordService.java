package com.shopping.auth;

import com.shopping.common.exception.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class PasswordService {

    private static final Pattern LEGACY_SHA256 = Pattern.compile("^[0-9a-fA-F]{64}$");
    private static final int BCRYPT_MAX_BYTES = 72;

    private final PasswordEncoder passwordEncoder;

    public PasswordService(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    public String encode(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    public boolean isLegacySha256(String storedHash) {
        return storedHash != null && LEGACY_SHA256.matcher(storedHash).matches();
    }

    public boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null) {
            return false;
        }
        if (isLegacySha256(storedHash)) {
            String candidate = sha256Hex(rawPassword);
            return MessageDigest.isEqual(
                    candidate.getBytes(StandardCharsets.US_ASCII),
                    storedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII)
            );
        }
        if (!storedHash.startsWith("$2a$")
                && !storedHash.startsWith("$2b$")
                && !storedHash.startsWith("$2y$")) {
            return false;
        }
        try {
            return passwordEncoder.matches(rawPassword, storedHash);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public void validateForRegistration(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 6) {
            throw ApiException.badRequest("密码长度至少为 6 个字符");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw ApiException.badRequest("密码的 UTF-8 长度不能超过 72 字节");
        }
    }

    private String sha256Hex(String rawPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
