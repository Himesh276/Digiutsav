package com.eventplatform.shared;

import java.util.Set;
import java.util.UUID;

public record AuthUser(
        UUID userId,
        String email,
        String fullName,
        Set<String> roles
) {
    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean isAdmin() {
        return roles.contains("ROLE_ADMIN") || roles.contains("ROLE_FINANCE_ADMIN");
    }
}
