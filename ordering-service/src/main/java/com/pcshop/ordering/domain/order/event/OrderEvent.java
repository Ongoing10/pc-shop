package com.pcshop.ordering.domain.order.event;

import java.time.LocalDateTime;

/**
 * Domain event của aggregate Order. Chỉ dùng trong ordering: application xử lý tác dụng phụ (voucher, sổ tiền),
 * adapter outbox dịch sang integration event (shared-events) rồi gửi Kafka.
 */
public sealed interface OrderEvent permits OrderPlaced, OrderStatusChanged, CancellationReasserted {

    String orderCode();

    LocalDateTime occurredAt();
}
