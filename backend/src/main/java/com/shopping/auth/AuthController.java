package com.shopping.auth;

import com.shopping.auth.dto.AuthResponse;
import com.shopping.auth.dto.ChangePasswordRequest;
import com.shopping.auth.dto.LoginRequest;
import com.shopping.auth.dto.RegisterRequest;
import com.shopping.auth.dto.UpdateProfileRequest;
import com.shopping.auth.dto.UserResponse;
import com.shopping.common.api.ApiResponse;
import com.shopping.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "认证", description = "用户注册、登录与当前用户")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "注册买家账号", description = "注册成功即返回登录令牌；管理员账号不能通过此接口注册。")
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok("注册成功", authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "登录", description = "支持现有 SHA2 演示账号，首次成功登录后会升级为 BCrypt。")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("登录成功", authService.login(request));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "当前登录用户", description = "根据 Bearer token 返回当前用户资料。")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ApiResponse.ok("获取成功", authService.currentUser(currentUser.userId()));
    }

    @PatchMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "修改当前用户资料", description = "目前只允许修改手机号；用户名和角色不可修改。")
    public ApiResponse<UserResponse> updateMe(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ApiResponse.ok("资料已更新", authService.updateProfile(currentUser.userId(), request));
    }

    @PostMapping("/change-password")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "修改当前用户密码", description = "需要验证当前密码；修改成功后旧 token 在过期前仍然有效。")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changePassword(currentUser.userId(), request);
        return ApiResponse.ok("密码修改成功", null);
    }
}
