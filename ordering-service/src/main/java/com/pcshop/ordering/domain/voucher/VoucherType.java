package com.pcshop.ordering.domain.voucher;

import com.pcshop.kernel.DomainException;

/** Loại giảm giá; {@link #code} lưu cột vouchers.type. */
public enum VoucherType {
    PERCENT(1),
    AMOUNT(2),
    FREE_SHIPPING(3);

    private final int code;

    VoucherType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static VoucherType of(Integer code) {
        if (code != null) {
            for (VoucherType t : values()) {
                if (t.code == code) {
                    return t;
                }
            }
        }
        throw DomainException.rule("type phải là 1 (giảm %), 2 (giảm tiền) hoặc 3 (miễn phí ship)");
    }
}
