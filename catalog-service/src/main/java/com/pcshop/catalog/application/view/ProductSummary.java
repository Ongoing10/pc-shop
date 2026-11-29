package com.pcshop.catalog.application.view;

import com.pcshop.catalog.domain.product.Product;

import java.math.BigDecimal;

/**
 * Thông tin rút gọn cho API nội bộ (Published Language cho cart, ordering, inventory, ai): đủ để hiển thị giỏ
 * và chụp snapshot order_items.
 */
public record ProductSummary(String productId, String sku, String name, String slug, String categoryCode,
                             String brandCode, BigDecimal price, BigDecimal originalPrice, String imageUrl,
                             Integer status, Integer warrantyMonths) {

    public static ProductSummary of(Product p) {
        return new ProductSummary(p.id(), p.sku(), p.name(), p.details().slug(), p.categoryCode(),
                p.details().brandCode(), p.price(), p.details().originalPrice(), p.primaryImageUrl(),
                p.status().code(), p.details().warrantyMonths());
    }
}
