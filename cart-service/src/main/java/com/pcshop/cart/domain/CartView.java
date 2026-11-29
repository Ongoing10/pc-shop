package com.pcshop.cart.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Giỏ đã định giá (trả cho client và ordering).
 *
 * @param subtotal tạm tính, chỉ gồm các dòng mua được
 */
public record CartView(List<Line> items, int totalQuantity, BigDecimal subtotal, List<String> warnings) {

    /**
     * Một dòng giỏ.
     *
     * @param available   số có thể bán ở mọi kho; null nếu inventory không phản hồi
     * @param purchasable đặt mua được ngay (đang bán, đủ hàng)
     * @param message     lý do không mua được
     */
    public record Line(String sku, int quantity, String productId, String name, String slug, String imageUrl,
                       String categoryCode, BigDecimal unitPrice, BigDecimal lineTotal, Integer available,
                       boolean purchasable, String message, Integer warrantyMonths) {
    }

    public static CartView empty() {
        return new CartView(List.of(), 0, BigDecimal.ZERO, List.of());
    }
}
