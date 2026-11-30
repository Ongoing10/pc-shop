package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.order.event.OrderEvent;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

/**
 * Gửi domain event ra ngoài context. Adapter dịch sang integration event (shared-events) và ghi outbox: PHẢI gọi
 * bên trong transaction của thay đổi nghiệp vụ, event chỉ tồn tại khi đơn đã ghi.
 */
public interface EventPublisher {

    Mono<Void> publish(List<OrderEvent> events);

    /** Idempotent consumer: đánh dấu đã xử lý event nhận về; false nếu đã xử lý trước đó (Kafka giao lại). */
    Mono<Boolean> markProcessed(UUID eventId, String consumer);
}
