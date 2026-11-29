package com.pcshop.ordering.application.view;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một dòng đơn trả cho client (snapshot sản phẩm lúc đặt). */
public record OrderItemView(Long id, Long orderId, String productId, String sku, String productName,
                            String productImageUrl, String categoryCode, BigDecimal unitPrice, Integer quantity,
                            BigDecimal discountAmount, BigDecimal lineTotal, Integer warrantyMonths,
                            LocalDateTime createdAt) {
}
