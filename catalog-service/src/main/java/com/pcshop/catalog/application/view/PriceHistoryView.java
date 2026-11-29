package com.pcshop.catalog.application.view;

import java.math.BigDecimal;
import java.time.Instant;

/** Một dòng lịch sử giá trả cho client. */
public record PriceHistoryView(String id, String productId, String sku, BigDecimal oldPrice, BigDecimal newPrice,
                               String reason, String changedBy, Instant changedAt) {
}
