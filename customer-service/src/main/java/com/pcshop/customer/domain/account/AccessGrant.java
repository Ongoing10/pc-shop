package com.pcshop.customer.domain.account;

import com.pcshop.kernel.DomainException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quyền của một tài khoản trong ứng dụng (value object): realm role và permission (client role của pcshop-backend).
 * Chỉ nhận role / permission của ứng dụng; role hệ thống của Keycloak (default-roles-pcshop...) không nằm ở đây.
 */
public record AccessGrant(List<String> realmRoles, List<String> permissions) {

    public static final Set<String> APP_REALM_ROLES = Set.of("CUSTOMER", "STAFF", "ADMIN");
    public static final Set<String> APP_PERMISSIONS =
            Set.of("product:write", "order:update-status", "inventory:write", "knowledge:write");

    /** Bỏ trùng, giữ thứ tự; role / permission ngoài danh sách của ứng dụng thì lỗi. */
    public AccessGrant {
        realmRoles = List.copyOf(new LinkedHashSet<>(realmRoles));
        permissions = List.copyOf(new LinkedHashSet<>(permissions == null ? List.of() : permissions));
        List<String> badRoles = realmRoles.stream().filter(r -> !APP_REALM_ROLES.contains(r)).toList();
        if (!badRoles.isEmpty()) {
            throw DomainException.rule("Realm role không hợp lệ: " + badRoles + ", chỉ nhận " + APP_REALM_ROLES);
        }
        List<String> badPerms = permissions.stream().filter(p -> !APP_PERMISSIONS.contains(p)).toList();
        if (!badPerms.isEmpty()) {
            throw DomainException.rule("Permission không hợp lệ: " + badPerms + ", chỉ nhận " + APP_PERMISSIONS);
        }
    }

    /** Tài khoản nhân viên: phải có STAFF hoặc ADMIN. */
    public void requireStaff() {
        if (realmRoles.stream().noneMatch(r -> r.equals("STAFF") || r.equals("ADMIN"))) {
            throw DomainException.rule("Tài khoản nhân viên cần realm role STAFF hoặc ADMIN");
        }
    }

    public boolean isAdmin() {
        return realmRoles.contains("ADMIN");
    }
}
