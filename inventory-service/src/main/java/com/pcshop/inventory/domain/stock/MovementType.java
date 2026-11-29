package com.pcshop.inventory.domain.stock;

/** Loại biến động kho; {@link #code} lưu cột stock_movements.type. */
public enum MovementType {
    IMPORT(1),
    SALE(2),
    RETURN(3),
    ADJUST(4);

    private final int code;

    MovementType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
