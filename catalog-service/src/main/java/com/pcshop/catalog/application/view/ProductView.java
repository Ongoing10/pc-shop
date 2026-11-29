package com.pcshop.catalog.application.view;

import com.pcshop.catalog.domain.product.Product;
import com.pcshop.catalog.domain.product.ProductDetails;
import com.pcshop.catalog.domain.product.ProductImage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Sản phẩm trả cho client (JSON giữ đúng tên trường như trước khi chuyển DDD). status: 1–4, xem ProductStatus. */
public record ProductView(String id, String sku, String name, String slug, String categoryCode, String brandCode,
                          String shortDescription, String description, BigDecimal price, BigDecimal originalPrice,
                          List<ProductImage> images, Map<String, Object> specs, Map<String, Object> compat,
                          List<String> tags, Integer warrantyMonths, Integer status, Double ratingAvg,
                          Integer ratingCount, Integer soldCount, String createdBy, Instant createdAt,
                          String updatedBy, Instant updatedAt) {

    public static ProductView of(Product p) {
        ProductDetails d = p.details();
        return new ProductView(p.id(), p.sku(), d.name(), d.slug(), d.categoryCode(), d.brandCode(),
                d.shortDescription(), d.description(), p.price(), d.originalPrice(), d.images(), d.specs(),
                d.compat(), d.tags(), d.warrantyMonths(), p.status().code(), p.ratingAvg(), p.ratingCount(),
                p.soldCount(), p.createdBy(), p.createdAt(), p.updatedBy(), p.updatedAt());
    }
}
