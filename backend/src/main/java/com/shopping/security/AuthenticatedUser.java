package com.shopping.security;

import java.security.Principal;

public record AuthenticatedUser(int userId, String username, int role) implements Principal {

    @Override
    public String getName() {
        return username;
    }

    public boolean isAdmin() {
        return role == 1;
    }

    public String authority() {
        return isAdmin() ? "ROLE_ADMIN" : "ROLE_BUYER";
    }
}

