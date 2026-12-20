package com.shopping.auth;

import java.time.LocalDateTime;

public record UserAccount(
        int userId,
        String username,
        String password,
        String phone,
        int role,
        LocalDateTime regTime
) {

    public boolean isAdmin() {
        return role == 1;
    }

    public UserAccount withPasswordHash(String newPasswordHash) {
        return new UserAccount(userId, username, newPasswordHash, phone, role, regTime);
    }
}

