package com.pcshop.customer.application;

import com.pcshop.contracts.AuthUser;
import com.pcshop.customer.application.port.out.CustomerPorts.CustomerQueries;
import com.pcshop.customer.application.port.out.CustomerPorts.ProfileRepository;
import com.pcshop.customer.application.view.ProfileView;
import com.pcshop.customer.domain.profile.CustomerProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDate;

/** Use case hồ sơ của chính người đang đăng nhập. */
@ApplicationScoped
public class ProfileService {

    @Inject
    ProfileRepository profiles;

    @Inject
    CustomerQueries queries;

    /** Hồ sơ (tự tạo ở lần gọi đầu tiên). */
    @Transactional
    public ProfileView me(AuthUser user) {
        getOrCreate(user);
        return queries.profile(user.id()).orElseThrow();
    }

    @Transactional
    public ProfileView update(AuthUser user, String phoneNumber, Integer gender, LocalDate birthDate) {
        CustomerProfile profile = getOrCreate(user);
        profile.updatePersonalInfo(phoneNumber, gender, birthDate);
        profiles.save(profile);
        return queries.profile(user.id()).orElseThrow();
    }

    /**
     * Khách đăng ký trên trang của Keycloak nên DB chưa có hồ sơ: tạo khi họ gọi API lần đầu
     * (just-in-time provisioning) từ thông tin có sẵn trong token.
     */
    private CustomerProfile getOrCreate(AuthUser user) {
        return profiles.findById(user.id()).orElseGet(() ->
                profiles.findOrCreate(user.id(), user.email(), user.displayName() == null ? "" : user.displayName()));
    }
}
