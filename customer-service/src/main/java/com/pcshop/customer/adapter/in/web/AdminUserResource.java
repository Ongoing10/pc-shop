package com.pcshop.customer.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.PageResponse;
import com.pcshop.contracts.ResponseData;
import com.pcshop.customer.application.UserAdminService;
import com.pcshop.customer.application.port.out.IdentityProvider;
import com.pcshop.customer.domain.account.AccessGrant;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;

import java.util.List;

/**
 * Màn hình "Quản lý người dùng" của trang admin shop:
 * tài khoản lấy từ Keycloak Admin API, ghép thêm hồ sơ trong DB của mình.
 */
@Path("/api/v1/admin/users")
@RolesAllowed("ADMIN")
public class AdminUserResource {

    public record CreateStaffRequest(
            @NotBlank @Pattern(regexp = "^[a-z0-9._-]{3,50}$", message = "Username 3-50 ký tự a-z, 0-9, . _ -") String username,
            @NotBlank @Email String email,
            @NotBlank String firstName,
            String lastName,
            @NotBlank @Size(min = 6, max = 100) String password,
            Boolean temporaryPassword,
            List<String> realmRoles,
            List<String> permissions) {
    }

    public record RolesRequest(@NotNull List<String> realmRoles, List<String> permissions) {
    }

    @Inject
    UserAdminService users;

    @Inject
    CurrentUser currentUser;

    @GET
    public ResponseData<PageResponse<UserAdminService.UserRow>> list(@QueryParam("keyword") String keyword,
                                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return ResponseData.success(users.list(keyword, page, size));
    }

    /** Chi tiết tài khoản + hồ sơ + role hiện tại (null profile nếu user chưa gọi API nào của shop). */
    @GET
    @Path("/{id}")
    public ResponseData<UserAdminService.UserDetail> detail(@PathParam("id") String id) {
        return ResponseData.success(users.detail(id));
    }

    /** Tạo tài khoản nhân viên trong Keycloak và gán role (realm role STAFF/ADMIN + permission). */
    @POST
    public ResponseData<UserAdminService.UserRoles> create(@Valid CreateStaffRequest r) {
        List<String> realmRoles = r.realmRoles() == null || r.realmRoles().isEmpty() ? List.of("STAFF") : r.realmRoles();
        return ResponseData.success(users.createStaff(
                new IdentityProvider.NewAccount(r.username(), r.email(), r.firstName(), r.lastName(), r.password(),
                        Boolean.TRUE.equals(r.temporaryPassword())),
                new AccessGrant(realmRoles, r.permissions())));
    }

    /** Đặt lại toàn bộ realm role + permission của ứng dụng (gửi danh sách đầy đủ, không phải phần thêm). */
    @PUT
    @Path("/{id}/roles")
    public ResponseData<UserAdminService.UserRoles> setRoles(@PathParam("id") String id, @Valid RolesRequest r) {
        return ResponseData.success(users.setRoles(currentUser.require(), id,
                new AccessGrant(r.realmRoles(), r.permissions())));
    }

    @PUT
    @Path("/{id}/lock")
    public ResponseData<String> lock(@PathParam("id") String id) {
        users.lock(currentUser.require(), id);
        return ResponseData.success("Đã khóa tài khoản " + id);
    }

    @PUT
    @Path("/{id}/unlock")
    public ResponseData<String> unlock(@PathParam("id") String id) {
        users.unlock(id);
        return ResponseData.success("Đã mở khóa tài khoản " + id);
    }
}
