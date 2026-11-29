package com.pcshop.catalog.application.view;

import java.math.BigDecimal;

/**
 * Bộ lọc của trang danh sách sản phẩm (công khai, chỉ ACTIVE); trường nào null thì bỏ qua.
 *
 * @param sort price|name|newest|sold|rating kèm ",asc"/",desc" (mặc định price,asc)
 */
public record ProductFilter(String category, String brand, BigDecimal minPrice, BigDecimal maxPrice, String sort,
                            String socket, String memoryType, String formFactor) {
}
