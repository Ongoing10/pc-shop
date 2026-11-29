package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;

/** Hình thức thanh toán; {@link #code} lưu cột orders.payment_method / payments.method. */
public enum PaymentMethod {
    COD(1),
    VNPAY(2),
    MOMO(3);

    private final int code;

    PaymentMethod(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isOnline() {
        return this != COD;
    }

    public static PaymentMethod of(int code) {
        for (PaymentMethod m : values()) {
            if (m.code == code) {
                return m;
            }
        }
        throw DomainException.rule("Hình thức thanh toán không hợp lệ: " + code);
    }
}
