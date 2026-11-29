package com.pcshop.ordering.domain.voucher;

import com.pcshop.kernel.Money;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Aggregate mã giảm giá: điều kiện áp dụng ({@link VoucherTerms}), số lượt đã dùng, bật/tắt.
 * Không xóa: ngừng dùng = {@link #deactivate}. Hai đơn dùng cùng lúc thì version (optimistic lock) chặn vượt lượt.
 */
public final class Voucher {

    private final Long id;
    private final String code;
    private VoucherTerms terms;
    private int usedCount;
    private boolean active;
    private final Long version;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Voucher(Long id, String code, VoucherTerms terms, int usedCount, boolean active, Long version,
                    LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.code = code;
        this.terms = terms;
        this.usedCount = usedCount;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Mã luôn viết hoa. */
    public static Voucher create(String code, VoucherTerms terms) {
        return new Voucher(null, normalize(code), terms, 0, true, null, null, null);
    }

    public static Voucher restore(Long id, String code, VoucherTerms terms, int usedCount, boolean active, Long version,
                                  LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Voucher(id, code, terms, usedCount, active, version, createdAt, updatedAt);
    }

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    public void update(VoucherTerms terms) {
        this.terms = terms;
    }

    public void activate() {
        active = true;
    }

    public void deactivate() {
        active = false;
    }

    /** Đang bật, trong thời gian áp dụng, chưa hết lượt (danh sách voucher hiện cho khách). */
    public boolean isAvailableAt(LocalDateTime now) {
        return active && withinPeriod(now) && !exhausted();
    }

    /**
     * Lý do voucher KHÔNG dùng được cho đơn này; rỗng = dùng được.
     *
     * @param subtotal        tiền hàng của cả đơn (so với đơn tối thiểu)
     * @param orderCategories danh mục có trong đơn
     * @param usedByUser      số lượt khách này đã dùng
     */
    public Optional<String> rejectionFor(Money subtotal, Collection<String> orderCategories, long usedByUser,
                                         LocalDateTime now) {
        if (!active) {
            return Optional.of("Mã giảm giá đã ngừng áp dụng");
        }
        if (terms.startAt() != null && now.isBefore(terms.startAt())) {
            return Optional.of("Mã giảm giá chưa đến thời gian áp dụng");
        }
        if (terms.endAt() != null && now.isAfter(terms.endAt())) {
            return Optional.of("Mã giảm giá đã hết hạn");
        }
        if (subtotal.isLessThan(terms.minOrder())) {
            return Optional.of("Đơn tối thiểu " + terms.minOrder().display() + " để dùng mã này");
        }
        if (exhausted()) {
            return Optional.of("Mã giảm giá đã hết lượt sử dụng");
        }
        List<String> allowed = terms.categories();
        if (!allowed.isEmpty() && (orderCategories == null || orderCategories.stream().noneMatch(allowed::contains))) {
            return Optional.of("Mã chỉ áp dụng cho danh mục " + allowed);
        }
        return perUserRejection(usedByUser);
    }

    /** Có giới hạn lượt mỗi khách không (application chỉ đếm lượt đã dùng khi cần). */
    public boolean limitsPerUser() {
        return terms.perUserLimit() != null;
    }

    /** Số tiền giảm trên {@code base} (phần tiền hàng thuộc danh mục áp dụng). Miễn phí ship: 0, xem {@link #isFreeShipping}. */
    public Money discountFor(Money base) {
        Money amount = switch (terms.type()) {
            case PERCENT -> base.percent(terms.value());
            case AMOUNT -> Money.of(terms.value()).min(base);
            case FREE_SHIPPING -> Money.ZERO;
        };
        return terms.maxDiscount() == null ? amount : amount.min(terms.maxDiscount());
    }

    public boolean isFreeShipping() {
        return terms.type() == VoucherType.FREE_SHIPPING;
    }

    /**
     * Ghi một lượt dùng cho đơn. Kiểm tra lại giới hạn vì từ lúc tính tiền đến lúc đặt người khác có thể đã dùng.
     *
     * @return lý do từ chối, hoặc lượt dùng mới (application lưu cùng voucher trong transaction đặt đơn)
     */
    public UsageResult use(Long orderId, UUID userId, long usedByUser, Money discount, LocalDateTime now) {
        if (exhausted()) {
            return UsageResult.rejected("Mã giảm giá đã hết lượt sử dụng");
        }
        Optional<String> perUser = perUserRejection(usedByUser);
        if (perUser.isPresent()) {
            return UsageResult.rejected(perUser.get());
        }
        usedCount++;
        return new UsageResult(new VoucherUsage(null, id, orderId, userId, discount, now), null);
    }

    /** Đơn bị hủy: trả lại một lượt. */
    public void release() {
        usedCount = Math.max(0, usedCount - 1);
    }

    public record UsageResult(VoucherUsage usage, String rejection) {

        static UsageResult rejected(String reason) {
            return new UsageResult(null, reason);
        }

        public boolean accepted() {
            return usage != null;
        }
    }

    private Optional<String> perUserRejection(long usedByUser) {
        return terms.perUserLimit() != null && usedByUser >= terms.perUserLimit()
                ? Optional.of("Bạn đã dùng hết lượt của mã này")
                : Optional.empty();
    }

    private boolean withinPeriod(LocalDateTime now) {
        return (terms.startAt() == null || !now.isBefore(terms.startAt()))
                && (terms.endAt() == null || !now.isAfter(terms.endAt()));
    }

    private boolean exhausted() {
        return terms.usageLimit() != null && usedCount >= terms.usageLimit();
    }

    public Long id() { return id; }
    public String code() { return code; }
    public VoucherTerms terms() { return terms; }
    public int usedCount() { return usedCount; }
    public boolean isActive() { return active; }
    public Long version() { return version; }
    public LocalDateTime createdAt() { return createdAt; }
    public LocalDateTime updatedAt() { return updatedAt; }
}
