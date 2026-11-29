package com.pcshop.inventory.application.view;

/** Còn hàng không: tổng số có thể bán ở mọi kho. */
public record StockResponse(String sku, int available, boolean inStock) {
}
