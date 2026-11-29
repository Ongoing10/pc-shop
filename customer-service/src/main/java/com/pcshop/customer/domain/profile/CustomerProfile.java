package com.pcshop.customer.domain.profile;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Aggregate hồ sơ nghiệp vụ của khách. TÀI KHOẢN (username, mật khẩu, khóa, role) nằm ở Identity (Keycloak);
 * hồ sơ chỉ giữ thông tin shop cần, id = sub của Keycloak. Tạo tự động ở lần gọi API đầu tiên.
 */
public final class CustomerProfile {

    private final UUID id;
    private final String displayName;
    private final String email;
    private String phoneNumber;
    private final Long avatarFileId;
    /** 0-Khác, 1-Nam, 2-Nữ */
    private Integer gender;
    private LocalDate birthDate;

    private CustomerProfile(UUID id, String displayName, String email, String phoneNumber, Long avatarFileId,
                            Integer gender, LocalDate birthDate) {
        this.id = id;
        this.displayName = displayName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.avatarFileId = avatarFileId;
        this.gender = gender;
        this.birthDate = birthDate;
    }

    public static CustomerProfile restore(UUID id, String displayName, String email, String phoneNumber,
                                          Long avatarFileId, Integer gender, LocalDate birthDate) {
        return new CustomerProfile(id, displayName, email, phoneNumber, avatarFileId, gender, birthDate);
    }

    /** Khách tự sửa thông tin liên hệ (số điện thoại đã kiểm tra định dạng ở API). */
    public void updatePersonalInfo(String phoneNumber, Integer gender, LocalDate birthDate) {
        this.phoneNumber = phoneNumber;
        this.gender = gender;
        this.birthDate = birthDate;
    }

    public UUID id() { return id; }
    public String displayName() { return displayName; }
    public String email() { return email; }
    public String phoneNumber() { return phoneNumber; }
    public Long avatarFileId() { return avatarFileId; }
    public Integer gender() { return gender; }
    public LocalDate birthDate() { return birthDate; }
}
