package com.pcshop.customer.application.port.out;

import com.pcshop.customer.domain.account.AccessGrant;

import java.util.List;

/**
 * Bounded context Identity (Keycloak, generic subdomain): tài khoản, mật khẩu, role. Customer là conformist:
 * dùng nguyên id (sub) và role của Keycloak. Adapter dịch lỗi HTTP của Keycloak sang BusinessException.
 */
public interface IdentityProvider {

    record Account(String id, String username, String email, String firstName, String lastName, Boolean enabled,
                   Boolean emailVerified, Long createdTimestamp) {
    }

    record NewAccount(String username, String email, String firstName, String lastName, String password,
                      boolean temporaryPassword) {
    }

    /** Tài khoản đã kích hoạt, email coi như đã xác minh. Trả id (sub) của user mới. */
    String create(NewAccount account);

    /** Đặt lại toàn bộ role của ứng dụng (thêm cái thiếu, gỡ cái thừa); 404 nếu user không tồn tại. */
    void applyGrant(String userId, AccessGrant grant);

    /** Khóa / mở khóa; user đang đăng nhập bị khóa khi token hết hạn. */
    void setEnabled(String userId, boolean enabled);

    /** Theo từ khóa (username, email, tên), phân trang. */
    List<Account> search(String keyword, int first, int max);

    int count(String keyword);

    Account account(String userId);

    /** Role hiện tại của ứng dụng (realm role + permission), đã sắp xếp. */
    AccessGrant grantOf(String userId);
}
