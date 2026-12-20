package com.shopping.auth;

import com.shopping.auth.dto.AuthResponse;
import com.shopping.auth.dto.ChangePasswordRequest;
import com.shopping.auth.dto.LoginRequest;
import com.shopping.auth.dto.RegisterRequest;
import com.shopping.auth.dto.UpdateProfileRequest;
import com.shopping.auth.dto.UserResponse;
import com.shopping.common.exception.ApiException;
import com.shopping.security.JwtService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int ROLE_BUYER = 0;

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordService passwordService, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        passwordService.validateForRegistration(request.password());
        String username = request.username().trim();
        String phone = normalizePhone(request.phone());

        if (userRepository.existsByUsername(username)) {
            throw ApiException.conflict("用户名已被注册");
        }

        String passwordHash = passwordService.encode(request.password());
        int userId;
        try {
            userId = userRepository.insert(username, passwordHash, phone, ROLE_BUYER);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("用户名已被注册");
        }

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.internal("注册后无法读取用户信息"));
        return issueResponse(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String username = request.username().trim();
        UserAccount user = userRepository.findByUsername(username).orElse(null);
        if (user == null || !passwordService.matches(request.password(), user.password())) {
            throw ApiException.invalidCredentials();
        }

        if (passwordService.isLegacySha256(user.password())) {
            String upgradedHash = passwordService.encode(request.password());
            userRepository.updatePassword(user.userId(), upgradedHash);
            user = user.withPasswordHash(upgradedHash);
        }
        return issueResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(int userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
    }

    @Transactional
    public UserResponse updateProfile(int userId, UpdateProfileRequest request) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
        userRepository.updatePhone(userId, normalizePhone(request.phone()));
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
    }

    @Transactional
    public void changePassword(int userId, ChangePasswordRequest request) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
        if (!passwordService.matches(request.currentPassword(), user.password())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "当前密码不正确");
        }
        passwordService.validateForRegistration(request.newPassword());
        userRepository.updatePassword(userId, passwordService.encode(request.newPassword()));
    }

    private AuthResponse issueResponse(UserAccount user) {
        JwtService.IssuedToken issued = jwtService.issueToken(user.userId(), user.username(), user.role());
        return new AuthResponse(issued.token(), "Bearer", issued.expiresInSeconds(), UserResponse.from(user));
    }

    private String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }
}
