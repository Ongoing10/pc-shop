package com.pcshop.ordering.domain.voucher;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoucherDiscountTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 10, 0);

    private static Voucher voucher(VoucherType type, String value, String maxDiscount) {
        return voucher(new VoucherTerms("V", type, new BigDecimal(value),
                maxDiscount == null ? null : Money.of(new BigDecimal(maxDiscount)), null, null, null, null, null, null));
    }

    private static Voucher voucher(VoucherTerms terms) {
        return Voucher.restore(1L, "V", terms, 0, true, 0L, null, null);
    }

    @Test
    void percentIsRoundedToWholeDong() {
        assertThat(voucher(VoucherType.PERCENT, "10", null).discountFor(Money.of(1234567))).isEqualTo(Money.of(123457));
    }

    @Test
    void percentIsCappedByMaxDiscount() {
        assertThat(voucher(VoucherType.PERCENT, "10", "500000").discountFor(Money.of(20000000)))
                .isEqualTo(Money.of(500000));
    }

    @Test
    void amountNeverExceedsBase() {
        assertThat(voucher(VoucherType.AMOUNT, "300000", null).discountFor(Money.of(200000))).isEqualTo(Money.of(200000));
        assertThat(voucher(VoucherType.AMOUNT, "300000", null).discountFor(Money.of(5000000))).isEqualTo(Money.of(300000));
    }

    @Test
    void freeShippingGivesNoGoodsDiscount() {
        assertThat(voucher(VoucherType.FREE_SHIPPING, "0", null).discountFor(Money.of(5000000))).isEqualTo(Money.ZERO);
    }

    @Test
    void termsRejectInvalidValues() {
        assertThatThrownBy(() -> voucher(VoucherType.PERCENT, "101", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> voucher(VoucherType.AMOUNT, "0", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new VoucherTerms("V", VoucherType.AMOUNT, BigDecimal.TEN, null, null, null, null, null,
                NOW, NOW.minusDays(1))).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectionExplainsWhyVoucherCannotBeUsed() {
        Voucher limited = voucher(new VoucherTerms("V", VoucherType.AMOUNT, BigDecimal.TEN, null, Money.of(1000),
                List.of("CPU"), null, 1, null, null));

        assertThat(limited.rejectionFor(Money.of(500), List.of("CPU"), 0, NOW)).hasValueSatisfying(r ->
                assertThat(r).startsWith("Đơn tối thiểu"));
        assertThat(limited.rejectionFor(Money.of(5000), List.of("GPU"), 0, NOW)).isPresent();
        assertThat(limited.rejectionFor(Money.of(5000), List.of("CPU"), 1, NOW)).hasValue("Bạn đã dùng hết lượt của mã này");
        assertThat(limited.rejectionFor(Money.of(5000), List.of("CPU"), 0, NOW)).isEmpty();
    }

    @Test
    void usageStopsAtLimitAndReleaseGivesItBack() {
        Voucher v = voucher(new VoucherTerms("V", VoucherType.AMOUNT, BigDecimal.TEN, null, null, null, 1, null, null, null));

        assertThat(v.use(1L, UUID.randomUUID(), 0, Money.of(10), NOW).accepted()).isTrue();
        assertThat(v.use(2L, UUID.randomUUID(), 0, Money.of(10), NOW).rejection()).isEqualTo("Mã giảm giá đã hết lượt sử dụng");
        v.release();
        assertThat(v.usedCount()).isZero();
    }
}
