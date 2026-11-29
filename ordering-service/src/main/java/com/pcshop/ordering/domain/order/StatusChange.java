package com.pcshop.ordering.domain.order;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Một lần đổi trạng thái (value object, ghi vào lịch sử đơn).
 * {@code from} null = lúc tạo đơn; {@code actor} null = hệ thống (Saga, job hủy quá hạn, cổng thanh toán).
 */
public record StatusChange(OrderStatus from, OrderStatus to, String reason, UUID actor, LocalDateTime at) {
}
