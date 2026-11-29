package com.pcshop.catalog.domain.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Thông tin sửa được của sản phẩm (value object). Schema linh hoạt theo loại linh kiện:
 * {@code specs} thông số để hiển thị; {@code compat} thông số CHUẨN HÓA cho rule engine (socket, memory_type, tdp_w...).
 *
 * @param slug          đã chuẩn hóa (xem Slugs), duy nhất (application kiểm tra)
 * @param originalPrice giá gốc gạch ngang khi đang giảm giá; null = không giảm
 */
public record ProductDetails(String name, String slug, String categoryCode, String brandCode, String shortDescription,
                             String description, BigDecimal originalPrice, List<ProductImage> images,
                             Map<String, Object> specs, Map<String, Object> compat, List<String> tags,
                             Integer warrantyMonths) {
}
