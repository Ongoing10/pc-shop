package com.pcshop.customer.adapter.out.keycloak;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.customer.adapter.out.keycloak.KeycloakAdminApi.KeycloakRole;
import com.pcshop.customer.application.port.out.IdentityProvider;
import com.pcshop.customer.domain.account.AccessGrant;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * ACL tới Keycloak Admin REST API. Chỉ đụng tới role của ứng dụng (CUSTOMER/STAFF/ADMIN và client role của
 * pcshop-backend); role hệ thống của Keycloak (default-roles-pcshop, offline_access...) giữ nguyên.
 * Lỗi HTTP của Keycloak dịch sang BusinessException có nghĩa với client của mình.
 */
@ApplicationScoped
public class KeycloakIdentityAdapter implements IdentityProvider {

    @Inject
    @RestClient
    KeycloakAdminApi keycloak;

    @ConfigProperty(name = "pcshop.security.permission-client-id", defaultValue = "pcshop-backend")
    String permissionClientId;

    @Override
    public String create(NewAccount a) {
        Map<String, Object> user = new HashMap<>();
        user.put("username", a.username());
        user.put("email", a.email());
        user.put("firstName", a.firstName());
        user.put("lastName", a.lastName());
        user.put("enabled", true);
        user.put("emailVerified", true);
        user.put("credentials", List.of(Map.of("type", "password", "value", a.password(),
                "temporary", a.temporaryPassword())));
        try (Response response = call(() -> keycloak.create(user))) {
            String location = response.getHeaderString("Location");
            if (location == null) {
                throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR, "Keycloak không trả về id user mới");
            }
            return location.substring(location.lastIndexOf('/') + 1);
        }
    }

    @Override
    public void applyGrant(String userId, AccessGrant grant) {
        call(() -> keycloak.get(userId));   // 404 rõ ràng nếu user không tồn tại

        List<KeycloakRole> currentRealm = call(() -> keycloak.userRealmRoles(userId)).stream()
                .filter(r -> AccessGrant.APP_REALM_ROLES.contains(r.name())).toList();
        List<KeycloakRole> addRealm = new ArrayList<>();
        for (String name : grant.realmRoles()) {
            if (currentRealm.stream().noneMatch(r -> r.name().equals(name))) {
                addRealm.add(call(() -> keycloak.realmRole(name)));
            }
        }
        List<KeycloakRole> removeRealm = currentRealm.stream()
                .filter(r -> !grant.realmRoles().contains(r.name())).toList();
        if (!addRealm.isEmpty()) {
            call(() -> { keycloak.addRealmRoles(userId, addRealm); return null; });
        }
        if (!removeRealm.isEmpty()) {
            call(() -> { keycloak.removeRealmRoles(userId, removeRealm); return null; });
        }

        String clientUuid = permissionClientUuid();
        List<KeycloakRole> currentPerms = call(() -> keycloak.userClientRoles(userId, clientUuid));
        List<KeycloakRole> addPerms = new ArrayList<>();
        for (String name : grant.permissions()) {
            if (currentPerms.stream().noneMatch(r -> r.name().equals(name))) {
                addPerms.add(call(() -> keycloak.clientRole(clientUuid, name)));
            }
        }
        List<KeycloakRole> removePerms = currentPerms.stream()
                .filter(r -> !grant.permissions().contains(r.name())).toList();
        if (!addPerms.isEmpty()) {
            call(() -> { keycloak.addClientRoles(userId, clientUuid, addPerms); return null; });
        }
        if (!removePerms.isEmpty()) {
            call(() -> { keycloak.removeClientRoles(userId, clientUuid, removePerms); return null; });
        }
    }

    @Override
    public void setEnabled(String userId, boolean enabled) {
        call(() -> { keycloak.update(userId, Map.of("enabled", enabled)); return null; });
    }

    @Override
    public List<Account> search(String keyword, int first, int max) {
        return call(() -> keycloak.search(keyword, first, max, true)).stream().map(KeycloakIdentityAdapter::account)
                .toList();
    }

    @Override
    public int count(String keyword) {
        return call(() -> keycloak.count(keyword));
    }

    @Override
    public Account account(String userId) {
        return account(call(() -> keycloak.get(userId)));
    }

    @Override
    public AccessGrant grantOf(String userId) {
        List<String> realmRoles = call(() -> keycloak.userRealmRoles(userId)).stream()
                .map(KeycloakRole::name).filter(AccessGrant.APP_REALM_ROLES::contains).sorted().toList();
        String clientUuid = permissionClientUuid();
        List<String> permissions = call(() -> keycloak.userClientRoles(userId, clientUuid)).stream()
                .map(KeycloakRole::name).filter(AccessGrant.APP_PERMISSIONS::contains).sorted().toList();
        return new AccessGrant(realmRoles, permissions);
    }

    // ------------------------------------------------------------------

    private static Account account(KeycloakAdminApi.KeycloakUser u) {
        return new Account(u.id(), u.username(), u.email(), u.firstName(), u.lastName(), u.enabled(),
                u.emailVerified(), u.createdTimestamp());
    }

    private String permissionClientUuid() {
        return call(() -> keycloak.findClients(permissionClientId)).stream()
                .filter(c -> permissionClientId.equals(c.clientId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                        "Không tìm thấy client " + permissionClientId + " trong Keycloak"))
                .id();
    }

    /** Lỗi HTTP từ Keycloak → BusinessException có nghĩa với client của mình. */
    private static <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (WebApplicationException e) {
            int status = e.getResponse() == null ? 500 : e.getResponse().getStatus();
            switch (status) {
                case 404 -> throw new BusinessException(ErrorCode.NOT_FOUND, "Keycloak: không tìm thấy user/role");
                case 409 -> throw new BusinessException(ErrorCode.CONFLICT, "Username hoặc email đã tồn tại");
                case 400 -> throw new BusinessException(ErrorCode.BAD_REQUEST, "Keycloak từ chối dữ liệu (kiểm tra chính sách mật khẩu, email)");
                case 401, 403 -> throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                        "Service account pcshop-backend thiếu quyền realm-management (cần view-users, manage-users, view-realm, view-clients)");
                default -> throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR, "Keycloak lỗi HTTP " + status);
            }
        }
    }
}
