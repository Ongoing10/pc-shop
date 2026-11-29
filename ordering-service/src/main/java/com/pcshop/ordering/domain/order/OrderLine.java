package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;

import java.time.LocalDateTime;

/**
 * Một dòng của đơn (entity con của aggregate Order): snapshot sản phẩm lúc đặt (tên, giá, ảnh),
 * không đổi theo catalog. {@code id} null khi chưa lưu.
 */
public record OrderLine(Long id, String productId, String sku, String productName, String productImageUrl,
                        String categoryCode, Money unitPrice, int quantity, Money discount, Money lineTotal,
                        Integer warrantyMonths, LocalDateTime createdAt) {

    public OrderLine {
        if (sku == null || sku.isBlank()) {
            throw DomainException.rule("Dòng đơn thiếu SKU");
        }
        if (quantity <= 0) {
            throw DomainException.rule("Số lượng của " + sku + " phải lớn hơn 0");
        }
    }

    /** Dòng mới lúc đặt hàng, chưa có giảm giá theo dòng. */
    public static OrderLine snapshot(String productId, String sku, String productName, String productImageUrl,
                                     String categoryCode, Money unitPrice, int quantity, Money lineTotal,
                                     Integer warrantyMonths, LocalDateTime now) {
        return new OrderLine(null, productId, sku, productName, productImageUrl, categoryCode, unitPrice, quantity,
                Money.ZERO, lineTotal, warrantyMonths, now);
    }
}
