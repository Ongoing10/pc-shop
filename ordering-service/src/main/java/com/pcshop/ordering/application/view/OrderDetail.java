package com.pcshop.ordering.application.view;

import java.util.List;

/** Chi tiết đơn kèm các dòng sản phẩm. */
public record OrderDetail(OrderView order, List<OrderItemView> items) {
}
