package com.pcshop.customer.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.ResponseData;
import com.pcshop.customer.application.ProfileService;
import com.pcshop.customer.application.view.ProfileView;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;

import java.time.LocalDate;
import java.util.List;

@Path("/api/v1/me")
@Authenticated
public class MeResource {

    public record MeResponse(String id, String username, String email, List<String> roles,
                             List<String> permissions, ProfileView profile) {
    }

    public record UpdateProfileRequest(
            @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại không hợp lệ") String phoneNumber,
            Integer gender,
            LocalDate birthDate) {
    }

    @Inject
    CurrentUser currentUser;

    @Inject
    ProfileService profiles;

    /** Thông tin tài khoản lấy từ token + hồ sơ trong DB (tự tạo ở lần gọi đầu tiên). */
    @GET
    public ResponseData<MeResponse> me() {
        AuthUser user = currentUser.require();
        return ResponseData.success(new MeResponse(user.id().toString(), user.username(), user.email(),
                user.roles(), user.permissions(), profiles.me(user)));
    }

    @PUT
    public ResponseData<ProfileView> update(@Valid UpdateProfileRequest request) {
        return ResponseData.success(profiles.update(currentUser.require(), request.phoneNumber(), request.gender(),
                request.birthDate()));
    }
}
