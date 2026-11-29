package com.pcshop.customer.application;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.PageResponse;
import com.pcshop.customer.application.port.out.CustomerPorts.CustomerQueries;
import com.pcshop.customer.application.port.out.CustomerPorts.ProfileRepository;
import com.pcshop.customer.application.port.out.IdentityProvider;
import com.pcshop.customer.application.view.ProfileView;
import com.pcshop.customer.domain.account.AccessGrant;
import com.pcshop.customer.domain.account.AccountPolicy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Use case "Quản lý người dùng" của admin shop: tài khoản ở Identity (Keycloak), ghép thêm hồ sơ của mình.
 */
@ApplicationScoped
public class UserAdminService {

    private static final Logger log = Logger.getLogger(UserAdminService.class);

    public record UserRow(String id, String username, String email, String fullName, boolean active,
                          String phoneNumber) {
    }

    public record UserDetail(String id, String username, String email, String firstName, String lastName,
                             boolean active, Boolean emailVerified, Long createdTimestamp, ProfileView profile,
                             List<String> realmRoles, List<String> permissions) {
    }

    public record UserRoles(String userId, List<String> realmRoles, List<String> permissions) {
    }

    @Inject
    IdentityProvider identity;

    @Inject
    ProfileRepository profiles;

    @Inject
    CustomerQueries queries;

    public PageResponse<UserRow> list(String keyword, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        List<IdentityProvider.Account> accounts = identity.search(keyword, safePage * safeSize, safeSize);
        // một truy vấn cho cả trang thay vì mỗi user một lần
        Map<UUID, String> phones = profiles.phonesOf(accounts.stream().map(a -> UUID.fromString(a.id())).toList());
        List<UserRow> rows = accounts.stream().map(a -> row(a, phones.get(UUID.fromString(a.id())))).toList();
        return PageResponse.of(rows, safePage, safeSize, identity.count(keyword));
    }

    /** Tài khoản + hồ sơ + role hiện tại (profile null nếu user chưa gọi API nào của shop). */
    public UserDetail detail(String id) {
        IdentityProvider.Account a = identity.account(id);
        AccessGrant grant = identity.grantOf(id);
        ProfileView profile = queries.profile(UUID.fromString(a.id())).orElse(null);
        return new UserDetail(a.id(), a.username(), a.email(), a.firstName(), a.lastName(),
                Boolean.TRUE.equals(a.enabled()), a.emailVerified(), a.createdTimestamp(), profile,
                grant.realmRoles(), grant.permissions());
    }

    /** Tạo tài khoản nhân viên rồi gán role (realm role STAFF/ADMIN + permission). */
    public UserRoles createStaff(IdentityProvider.NewAccount account, AccessGrant grant) {
        grant.requireStaff();
        String userId = identity.create(account);
        try {
            identity.applyGrant(userId, grant);
        } catch (RuntimeException e) {
            log.errorf(e, "Đã tạo user %s (%s) nhưng gán role lỗi", account.username(), userId);
            throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                    "Đã tạo tài khoản " + userId + " nhưng gán quyền lỗi, hãy gán lại bằng PUT /admin/users/" + userId + "/roles");
        }
        return roles(userId, grant);
    }

    /** Đặt lại toàn bộ realm role + permission của ứng dụng (danh sách đầy đủ, không phải phần thêm). */
    public UserRoles setRoles(AuthUser actor, String userId, AccessGrant grant) {
        AccountPolicy.checkRoleChange(actor.id().toString(), userId, grant);
        identity.applyGrant(userId, grant);
        return roles(userId, grant);
    }

    public void lock(AuthUser actor, String userId) {
        AccountPolicy.checkLock(actor.id().toString(), userId);
        identity.setEnabled(userId, false);
    }

    public void unlock(String userId) {
        identity.setEnabled(userId, true);
    }

    private static UserRoles roles(String userId, AccessGrant grant) {
        return new UserRoles(userId, grant.realmRoles(), grant.permissions());
    }

    private static UserRow row(IdentityProvider.Account a, String phone) {
        String fullName = ((a.firstName() == null ? "" : a.firstName()) + " "
                + (a.lastName() == null ? "" : a.lastName())).trim();
        return new UserRow(a.id(), a.username(), a.email(), fullName, Boolean.TRUE.equals(a.enabled()), phone);
    }
}
