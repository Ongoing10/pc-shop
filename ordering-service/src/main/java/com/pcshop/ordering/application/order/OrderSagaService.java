package com.pcshop.ordering.application.order;

import com.pcshop.ordering.application.port.out.EventPublisher;
import com.pcshop.ordering.application.port.out.OrderRepository;
import com.pcshop.ordering.domain.order.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Bước của ordering trong Saga đặt hàng (choreography):
 * <pre>
 * POST /orders → PENDING + order.created ─► inventory giữ hàng
 *   stock.reserved      → COD: CONFIRMED · online: AWAITING_PAYMENT (quá hạn thanh toán: OrderTimeoutJob hủy)
 *   stock.reserve-failed → CANCELLED (không cần bù trừ: inventory chưa giữ gì)
 *   đơn đã bị hủy trước khi hàng được giữ → phát lại order.cancelled để inventory nhả hàng
 * </pre>
 * Quyết định nằm trong {@link Order#stockReserved} / {@link Order#stockReserveFailed}. Mỗi event xử lý trong một
 * transaction cùng dòng processed_events, nên Kafka giao lại cũng không xử lý hai lần.
 */
@Service
public class OrderSagaService {

    private static final Logger log = LoggerFactory.getLogger(OrderSagaService.class);
    private static final String CONSUMER = "ordering-service";
    private static final int MAX_REASON = 255;

    private final OrderRepository orders;
    private final OrderCommandService commands;
    private final EventPublisher events;

    public OrderSagaService(OrderRepository orders, OrderCommandService commands, EventPublisher events) {
        this.orders = orders;
        this.commands = commands;
        this.events = events;
    }

    @Transactional
    public Mono<Void> onStockReserved(UUID eventId, String orderCode) {
        return firstTime(eventId, orderCode)
                .flatMap(order -> {
                    if (!order.stockReserved(LocalDateTime.now())) {
                        log.warn("Bỏ qua stock.reserved của đơn {} ở trạng thái {}", order.code(), order.status());
                        return Mono.empty();
                    }
                    return commands.persist(order);
                })
                .then();
    }

    @Transactional
    public Mono<Void> onStockReserveFailed(UUID eventId, String orderCode, String sku, String detail) {
        String reason = "Không đủ hàng: " + sku + (detail == null ? "" : " (" + detail + ")");
        String trimmed = reason.length() > MAX_REASON ? reason.substring(0, MAX_REASON) : reason;
        return firstTime(eventId, orderCode)
                .filter(order -> order.stockReserveFailed(trimmed, LocalDateTime.now()))
                .flatMap(commands::persist)
                .then();
    }

    /** Đơn của event, chỉ khi event chưa được xử lý lần nào. */
    private Mono<Order> firstTime(UUID eventId, String orderCode) {
        return events.markProcessed(eventId, CONSUMER)
                .filter(Boolean::booleanValue)
                .flatMap(isNew -> orders.findByCode(orderCode)
                        .switchIfEmpty(Mono.fromRunnable(() -> log.warn("Event Saga của đơn không tồn tại: {}", orderCode))));
    }
}
