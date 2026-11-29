package com.pcshop.catalog.domain.product;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Một lần đổi giá (value object), ghi vào lịch sử giá cùng lúc đổi giá sản phẩm; chỉ thêm, không sửa.
 *
 * @param reason INITIAL, MANUAL, PROMOTION, BULK, BULK_IMPORT, IMPORT...
 */
public record PriceChange(String productId, String sku, BigDecimal oldPrice, BigDecimal newPrice, String reason,
                          String changedBy, Instant changedAt) {
}
