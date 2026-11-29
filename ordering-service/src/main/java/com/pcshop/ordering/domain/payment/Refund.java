package com.pcshop.ordering.domain.payment;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Aggregate yêu cầu hoàn tiền: tạo tự động khi hủy/trả đơn đã thu tiền, hoặc tiền về sau khi đơn đã hủy.
 * Nhân viên hoàn trên trang quản trị của cổng (hoặc trả tiền mặt với COD) rồi đánh dấu {@link #complete}.
 * Mỗi lần thanh toán tối đa một yêu cầu (kiểm tra ở application qua repository).
 */
public final class Refund {

    public enum Status {
        PENDING(1), COMPLETED(2);

        private final int code;

        Status(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        public static Status of(int code) {
            return code == COMPLETED.code ? COMPLETED : PENDING;
        }
    }

    private static final int MAX_REASON = 255;

    private final Long id;
    private final Long paymentId;
    private final Money amount;
    private final String reason;
    private Status status;
    private String providerRefundId;
    private final UUID createdBy;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private Refund(Long id, Long paymentId, Money amount, String reason, Status status, String providerRefundId,
                   UUID createdBy, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.amount = amount;
        this.reason = reason;
        this.status = status;
        this.providerRefundId = providerRefundId;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Hoàn toàn bộ số tiền của một lần thanh toán thành công. {@code actor} null = hệ thống. */
    public static Refund requestFor(Payment payment, String reason, UUID actor, LocalDateTime now) {
        if (!payment.isSucceeded()) {
            throw DomainException.rule("Chỉ hoàn tiền cho lần thanh toán thành công");
        }
        String r = reason == null ? null : reason.length() > MAX_REASON ? reason.substring(0, MAX_REASON) : reason;
        return new Refund(null, payment.id(), payment.amount(), r, Status.PENDING, null, actor, now, now);
    }

    public static Refund restore(Long id, Long paymentId, Money amount, String reason, Status status,
                                 String providerRefundId, UUID createdBy, LocalDateTime createdAt,
                                 LocalDateTime updatedAt) {
        return new Refund(id, paymentId, amount, reason, status, providerRefundId, createdBy, createdAt, updatedAt);
    }

    /** Nhân viên đã hoàn tiền xong. */
    public void complete(String providerRefundId, LocalDateTime now) {
        if (status == Status.COMPLETED) {
            throw DomainException.rule("Yêu cầu này đã hoàn tiền");
        }
        status = Status.COMPLETED;
        this.providerRefundId = providerRefundId;
        updatedAt = now;
    }

    public Long id() { return id; }
    public Long paymentId() { return paymentId; }
    public Money amount() { return amount; }
    public String reason() { return reason; }
    public Status status() { return status; }
    public String providerRefundId() { return providerRefundId; }
    public UUID createdBy() { return createdBy; }
    public LocalDateTime createdAt() { return createdAt; }
    public LocalDateTime updatedAt() { return updatedAt; }
}
