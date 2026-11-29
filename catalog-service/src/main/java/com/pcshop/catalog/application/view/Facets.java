package com.pcshop.catalog.application.view;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Giá trị cho bộ lọc của một danh mục: thương hiệu, khoảng giá, thông số tương thích (socket, memoryType...). */
public record Facets(List<String> brands, PriceRange priceRange, Map<String, List<String>> compat) {

    public record PriceRange(BigDecimal min, BigDecimal max) {
    }
}
