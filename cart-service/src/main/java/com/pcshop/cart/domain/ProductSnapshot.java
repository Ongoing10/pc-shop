package com.pcshop.cart.domain;

import java.math.BigDecimal;

/**
 * Sản phẩm như cart thấy (value object, dịch từ API catalog): giá hiện tại và có đang bán không.
 * Giá KHÔNG lưu trong giỏ, luôn lấy mới khi xem giỏ.
 */
public record ProductSnapshot(String productId, String sku, String name, String slug, String categoryCode,
                              BigDecimal price, String imageUrl, boolean onSale, Integer warrantyMonths) {
}
