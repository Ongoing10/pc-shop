package com.pcshop.customer.application.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Hồ sơ trả cho client (JSON giữ đúng tên và thứ tự trường như trước khi chuyển DDD). gender: 0 khác, 1 nam, 2 nữ. */
public record ProfileView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt, UUID id,
                          String displayName, String email, String phoneNumber, Long avatarFileId, Integer gender,
                          LocalDate birthDate) {
}
