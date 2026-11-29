package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;

import java.util.EnumSet;
import java.util.Set;

/**
 * Vòng đời đơn hàng. {@link #code} là giá trị lưu cột orders.status và trả cho client (giữ nguyên 1–8).
 * <pre>
 * PENDING ─(Saga giữ hàng)→ CONFIRMED (COD) / AWAITING_PAYMENT (online) → PAID → CONFIRMED → SHIPPING → COMPLETED
 *    └→ CANCELLED (hết hàng, khách/nhân viên hủy, quá hạn thanh toán)          SHIPPING / COMPLETED → RETURNED
 * </pre>
 * CANCELLED và RETURNED là trạng thái cuối.
 */
public enum OrderStatus {
    PENDING(1),
    AWAITING_PAYMENT(2),
    PAID(3),
    CONFIRMED(4),
    SHIPPING(5),
    COMPLETED(6),
    CANCELLED(7),
    RETURNED(8);

    private static final Set<OrderStatus> CUSTOMER_CANCELLABLE = EnumSet.of(PENDING, AWAITING_PAYMENT, CONFIRMED);

    private final int code;

    OrderStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static OrderStatus of(int code) {
        for (OrderStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw DomainException.rule("Trạng thái đơn không hợp lệ: " + code);
    }

    /** Mọi bước chuyển hợp lệ, kể cả bước chỉ Saga/hệ thống được làm. */
    public boolean canTransitionTo(OrderStatus to) {
        return switch (this) {
            case PENDING -> to == CONFIRMED || to == AWAITING_PAYMENT || to == CANCELLED;
            case AWAITING_PAYMENT -> to == PAID || to == CANCELLED;
            case PAID -> to == CONFIRMED || to == CANCELLED;
            case CONFIRMED -> to == SHIPPING || to == CANCELLED;
            case SHIPPING -> to == COMPLETED || to == RETURNED;
            case COMPLETED -> to == RETURNED;
            case CANCELLED, RETURNED -> false;
        };
    }

    /**
     * Bước nhân viên được chuyển tay: như {@link #canTransitionTo} nhưng PENDING (đang giữ hàng) chỉ được hủy,
     * việc xác nhận là của Saga. AWAITING_PAYMENT → PAID: nhân viên xác nhận chuyển khoản / trả tại quầy.
     */
    public boolean staffCanTransitionTo(OrderStatus to) {
        return this == PENDING ? to == CANCELLED : canTransitionTo(to);
    }

    /** Khách tự hủy được khi đơn chưa giao (còn phải chưa thanh toán, xem Order.cancelByCustomer). */
    public boolean customerCancellable() {
        return CUSTOMER_CANCELLABLE.contains(this);
    }

    /** Chuyển sang trạng thái này phải ghi lý do. */
    public boolean requiresReason() {
        return this == CANCELLED || this == RETURNED;
    }
}
