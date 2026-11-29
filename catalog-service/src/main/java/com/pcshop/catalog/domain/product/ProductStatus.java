package com.pcshop.catalog.domain.product;

import com.pcshop.kernel.DomainException;

/**
 * Vòng đời sản phẩm (thay cho xóa mềm); {@link #code} lưu trường products.status và trả cho client.
 * DRAFT → ACTIVE ↔ HIDDEN, → DISCONTINUED. Đã công bố thì không quay về DRAFT.
 */
public enum ProductStatus {
    DRAFT(1),
    ACTIVE(2),
    HIDDEN(3),
    DISCONTINUED(4);

    private final int code;

    ProductStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ProductStatus of(int code) {
        for (ProductStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw DomainException.rule("Trạng thái không hợp lệ: " + code);
    }

    /** Đã công bố: API nội bộ (cart, ordering) thấy được, kể cả đã ẩn / ngừng bán. */
    public boolean isPublished() {
        return this != DRAFT;
    }

    /** Ẩn / ngừng bán: rút khỏi cửa hàng và kho tri thức AI. */
    public boolean isWithdrawn() {
        return this == HIDDEN || this == DISCONTINUED;
    }
}
