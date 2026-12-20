package com.shopping.auth.dto;

import com.shopping.auth.UserAccount;

public record UserResponse(
        int id,
        String username,
        String phone,
        int role
) {

    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.userId(), user.username(), user.phone(), user.role());
    }
}

