package com.pcshop.ordering.domain.voucher;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Điều kiện của voucher do admin nhập (value object, tự kiểm tra khi tạo).
 *
 * @param value          % (PERCENT, tối đa 100) hoặc số tiền (AMOUNT); FREE_SHIPPING bỏ qua
 * @param categories     mã danh mục được áp dụng, rỗng = mọi danh mục
 * @param usageLimit     tổng số lượt, null = không giới hạn
 * @param perUserLimit   số lượt mỗi khách, null = không giới hạn
 */
public record VoucherTerms(String name, VoucherType type, BigDecimal value, Money maxDiscount, Money minOrder,
                           List<String> categories, Integer usageLimit, Integer perUserLimit, LocalDateTime startAt,
                           LocalDateTime endAt) {

    public VoucherTerms {
        if (type == VoucherType.PERCENT && value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw DomainException.rule("Giảm theo % không được quá 100");
        }
        if (type != VoucherType.FREE_SHIPPING && value.signum() == 0) {
            throw DomainException.rule("Giá trị giảm phải lớn hơn 0");
        }
        if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
            throw DomainException.rule("endAt phải sau startAt");
        }
        minOrder = minOrder == null ? Money.ZERO : minOrder;
        categories = categories == null ? List.of() : List.copyOf(categories);
    }
}
