package com.pcshop.inventory.domain.reservation;

import com.pcshop.kernel.DomainException;

/** Không đủ hàng cho một SKU của đơn: Saga trả lời stock.reserve-failed, không giữ gì. */
public class InsufficientStockException extends DomainException {

    private final String sku;

    public InsufficientStockException(String sku, String message) {
        super(Kind.CONFLICT, message);
        this.sku = sku;
    }

    public String sku() {
        return sku;
    }
}
