package com.pcshop.inventory.application.view;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một dòng tồn kho (SKU × kho) trả cho client; JSON giữ đúng tên trường như trước khi chuyển DDD. */
public record InventoryView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt,
                            Long id, String productId, String sku, Long warehouseId, int quantity,
                            int reservedQuantity, int minQuantity, long version) {

    public int available() {
        return quantity - reservedQuantity;
    }
}
