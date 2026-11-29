package com.pcshop.media.domain;

import java.util.Set;
import java.util.UUID;

/** Người thao tác trên file (value object, dịch từ token ở application): id, realm role, permission. */
public record Actor(UUID id, Set<String> roles, Set<String> permissions) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
