package com.pcshop.inventory.application.view;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một phiếu biến động kho trả cho client. type: 1 nhập, 2 xuất bán, 3 hoàn trả, 4 điều chỉnh. */
public record StockMovementView(Long id, String sku, Long warehouseId, int type, int quantity, Integer quantityAfter,
                                String referenceType, String referenceCode, String note, UUID createdBy,
                                LocalDateTime createdAt) {
}
