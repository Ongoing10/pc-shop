package com.pcshop.inventory.application.view;

import java.time.LocalDateTime;
import java.util.UUID;

/** Kho trả cho client. isActive: 1 bật, 0 tắt. */
public record WarehouseView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt,
                            Long id, String code, String name, String address, int isActive) {
}
