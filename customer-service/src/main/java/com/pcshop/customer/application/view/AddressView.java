package com.pcshop.customer.application.view;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một địa chỉ trong sổ trả cho client. */
public record AddressView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt, Long id,
                          UUID userId, String receiverName, String receiverPhone, String provinceCode,
                          String provinceName, String wardCode, String wardName, String addressDetail,
                          boolean isDefault) {
}
