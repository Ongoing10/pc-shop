package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;

/** Tình trạng tiền của cả đơn (khác trạng thái từng lần thanh toán); {@link #code} lưu cột orders.payment_status. */
public enum PaymentStatus {
    UNPAID(1),
    PAID(2),
    REFUNDED(3);

    private final int code;

    PaymentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static PaymentStatus of(int code) {
        for (PaymentStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw DomainException.rule("Trạng thái thanh toán không hợp lệ: " + code);
    }
}
