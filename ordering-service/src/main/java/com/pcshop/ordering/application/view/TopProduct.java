package com.pcshop.ordering.application.view;

import java.math.BigDecimal;

/** Sản phẩm bán chạy: tổng số lượng và doanh thu trong khoảng thời gian. */
public record TopProduct(String sku, String productName, long quantity, BigDecimal revenue) {
}
