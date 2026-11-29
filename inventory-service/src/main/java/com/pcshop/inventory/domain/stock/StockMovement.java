package com.pcshop.inventory.domain.stock;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Phiếu biến động kho (value object, chỉ thêm, không sửa), do {@link StockItem} sinh ra mỗi lần số lượng thay đổi.
 *
 * @param quantity      có dấu: + nhập/hoàn, − xuất/giảm
 * @param quantityAfter tồn của dòng sau biến động
 * @param createdBy     null = hệ thống (Saga)
 */
public record StockMovement(String sku, Long warehouseId, MovementType type, int quantity, int quantityAfter,
                            String referenceType, String referenceCode, String note, UUID createdBy,
                            LocalDateTime createdAt) {
}
