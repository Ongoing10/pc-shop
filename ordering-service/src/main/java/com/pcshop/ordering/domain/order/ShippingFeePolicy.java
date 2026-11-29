package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.Money;

import java.util.List;

/**
 * Quy tắc phí vận chuyển (domain policy): miễn phí khi tiền hàng sau giảm ≥ {@code freeThreshold};
 * tỉnh có kho ({@code innerProvinces}) tính {@code innerFee}; còn lại {@code outerFee}.
 * Giá trị lấy từ cấu hình pcshop.shipping (config/ShippingProperties).
 */
public record ShippingFeePolicy(List<String> innerProvinces, Money innerFee, Money outerFee, Money freeThreshold) {

    public ShippingFeePolicy {
        innerProvinces = List.copyOf(innerProvinces);
    }

    /** {@code provinceCode} null = chưa chọn địa chỉ, tính theo mức ngoại vùng. */
    public Money feeFor(String provinceCode, Money amountAfterDiscount) {
        if (amountAfterDiscount.isGreaterThanOrEqual(freeThreshold)) {
            return Money.ZERO;
        }
        return provinceCode != null && innerProvinces.contains(provinceCode) ? innerFee : outerFee;
    }
}
