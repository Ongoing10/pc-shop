package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;

import java.util.List;

/**
 * Tiền của đơn (value object): tổng = max(tiền hàng − giảm giá, 0) + phí ship.
 * {@link #of} tự tính tổng; {@link #restore} dựng lại từ DB đúng như đã lưu.
 */
public record OrderPricing(Money subtotal, Money discount, Money shippingFee, Money total) {

    public static OrderPricing of(Money subtotal, Money discount, Money shippingFee) {
        return new OrderPricing(subtotal, discount, shippingFee, subtotal.minusFloorZero(discount).plus(shippingFee));
    }

    public static OrderPricing restore(Money subtotal, Money discount, Money shippingFee, Money total) {
        return new OrderPricing(subtotal, discount, shippingFee, total);
    }

    /** Tiền hàng phải bằng tổng thành tiền các dòng. */
    void checkMatches(List<OrderLine> lines) {
        Money sum = lines.stream().map(OrderLine::lineTotal).reduce(Money.ZERO, Money::plus);
        if (!sum.equals(subtotal)) {
            throw DomainException.rule("Tiền hàng " + subtotal.display() + " không khớp tổng các dòng " + sum.display());
        }
    }
}
