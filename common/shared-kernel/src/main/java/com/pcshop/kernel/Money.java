package com.pcshop.kernel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Số tiền VND (value object, bất biến), luôn không âm. So sánh theo giá trị
 * (100 bằng 100.00), không theo scale như BigDecimal.equals.
 */
public final class Money implements Comparable<Money> {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        this.amount = amount;
    }

    /** Số tiền không âm; null hoặc âm thì lỗi. */
    public static Money of(BigDecimal amount) {
        if (amount == null) {
            throw DomainException.rule("Số tiền không được để trống");
        }
        if (amount.signum() < 0) {
            throw DomainException.rule("Số tiền không được âm: " + amount.toPlainString());
        }
        return new Money(amount);
    }

    public static Money of(long amount) {
        return of(BigDecimal.valueOf(amount));
    }

    /** null → null (cột tiền không bắt buộc, vd giảm tối đa của voucher). */
    public static Money ofNullable(BigDecimal amount) {
        return amount == null ? null : of(amount);
    }

    public BigDecimal amount() {
        return amount;
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    /** Trừ, không xuống dưới 0 (giảm giá lớn hơn tiền hàng thì còn 0). */
    public Money minusFloorZero(Money other) {
        return new Money(amount.subtract(other.amount).max(BigDecimal.ZERO));
    }

    public Money times(int quantity) {
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)));
    }

    /** {@code percent}% của số tiền, làm tròn tới đồng. */
    public Money percent(BigDecimal percent) {
        return new Money(amount.multiply(percent).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP));
    }

    public Money min(Money other) {
        return compareTo(other) <= 0 ? this : other;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isLessThan(Money other) {
        return compareTo(other) < 0;
    }

    public boolean isGreaterThanOrEqual(Money other) {
        return compareTo(other) >= 0;
    }

    /** Hiển thị trong thông báo lỗi: "1500000đ". */
    public String display() {
        return amount.stripTrailingZeros().toPlainString() + "đ";
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Money m && amount.compareTo(m.amount) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount.stripTrailingZeros());
    }

    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
