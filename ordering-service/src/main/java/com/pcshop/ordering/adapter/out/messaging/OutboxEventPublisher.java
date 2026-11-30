package com.pcshop.ordering.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.events.Events;
import com.pcshop.events.Topics;
import com.pcshop.ordering.application.port.out.EventPublisher;
import com.pcshop.ordering.domain.order.OrderLine;
import com.pcshop.ordering.domain.order.OrderStatus;
import com.pcshop.ordering.domain.order.event.CancellationReasserted;
import com.pcshop.ordering.domain.order.event.OrderEvent;
import com.pcshop.ordering.domain.order.event.OrderPlaced;
import com.pcshop.ordering.domain.order.event.OrderStatusChanged;
import io.r2dbc.postgresql.codec.Json;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Transactional outbox + idempotent consumer của ordering. Dịch domain event của đơn sang integration event
 * (Published Language trong shared-events) rồi ghi bảng outbox_events; OutboxRelay gửi lên Kafka sau khi commit.
 * <ul>
 *   <li>OrderPlaced → order.created (inventory giữ hàng) + order.status-changed (báo khách)</li>
 *   <li>OrderStatusChanged → order.status-changed, và theo trạng thái đích: CANCELLED → order.cancelled,
 *       SHIPPING → order.shipped, COMPLETED → order.completed, RETURNED (từ COMPLETED) → order.returned</li>
 *   <li>CancellationReasserted → order.cancelled (bù trừ Saga)</li>
 * </ul>
 */
@Component
public class OutboxEventPublisher implements EventPublisher {

    private record Message(String topic, String key, Object payload) {
    }

    private final R2dbcEntityTemplate template;
    private final DatabaseClient db;
    private final ObjectMapper mapper;

    public OutboxEventPublisher(R2dbcEntityTemplate template, DatabaseClient db, ObjectMapper mapper) {
        this.template = template;
        this.db = db;
        this.mapper = mapper;
    }

    @Override
    public Mono<Void> publish(List<OrderEvent> events) {
        return Flux.fromIterable(events)
                .concatMapIterable(OutboxEventPublisher::translate)
                .concatMap(this::insert)
                .then();
    }

    @Override
    public Mono<Boolean> markProcessed(UUID eventId, String consumer) {
        return db.sql("INSERT INTO processed_events (event_id, consumer) VALUES (:id, :consumer) ON CONFLICT DO NOTHING")
                .bind("id", eventId)
                .bind("consumer", consumer)
                .fetch()
                .rowsUpdated()
                .map(rows -> rows > 0);
    }

    /** Một domain event có thể thành nhiều integration event (thứ tự giữ nguyên trong outbox). */
    private static List<Message> translate(OrderEvent event) {
        Instant now = Instant.now();
        List<Message> out = new ArrayList<>();
        switch (event) {
            case OrderPlaced e -> {
                out.add(new Message(Topics.ORDER_CREATED, e.orderCode(), new Events.OrderCreated(UUID.randomUUID(),
                        e.orderCode(), e.userId(), items(e.lines()), e.total().amount(), now)));
                out.add(new Message(Topics.ORDER_STATUS_CHANGED, e.orderCode(), new Events.OrderStatusChanged(
                        UUID.randomUUID(), e.orderCode(), e.userId(), e.customerEmail(), e.receiverName(), null,
                        OrderStatus.PENDING.code(), "Đặt hàng", e.total().amount(), now)));
            }
            case OrderStatusChanged e -> {
                switch (e.to()) {
                    case CANCELLED -> out.add(cancelled(e.orderCode(), e.reason(), now));
                    case SHIPPING -> out.add(new Message(Topics.ORDER_SHIPPED, e.orderCode(),
                            new Events.OrderShipped(UUID.randomUUID(), e.orderCode(), now)));
                    case COMPLETED -> out.add(new Message(Topics.ORDER_COMPLETED, e.orderCode(),
                            new Events.OrderCompleted(UUID.randomUUID(), e.orderCode(), items(e.lines()), now)));
                    case RETURNED -> {
                        // trả sau khi hoàn tất thì catalog trừ lại sold_count
                        if (e.from() == OrderStatus.COMPLETED) {
                            out.add(new Message(Topics.ORDER_RETURNED, e.orderCode(),
                                    new Events.OrderReturned(UUID.randomUUID(), e.orderCode(), items(e.lines()), now)));
                        }
                    }
                    default -> {
                    }
                }
                out.add(new Message(Topics.ORDER_STATUS_CHANGED, e.orderCode(), new Events.OrderStatusChanged(
                        UUID.randomUUID(), e.orderCode(), e.userId(), e.customerEmail(), e.receiverName(),
                        e.from() == null ? null : e.from().code(), e.to().code(), e.reason(), e.total().amount(), now)));
            }
            case CancellationReasserted e -> out.add(cancelled(e.orderCode(), e.reason(), now));
        }
        return out;
    }

    private static Message cancelled(String orderCode, String reason, Instant now) {
        return new Message(Topics.ORDER_CANCELLED, orderCode,
                new Events.OrderCancelled(UUID.randomUUID(), orderCode, reason, now));
    }

    private static List<Events.OrderItem> items(List<OrderLine> lines) {
        return lines.stream().map(l -> new Events.OrderItem(l.sku(), l.quantity(), l.unitPrice().amount())).toList();
    }

    /** Ghi một event của đơn; aggregate_id = mã đơn (key Kafka, các event của một đơn đi đúng thứ tự). */
    private Mono<Void> insert(Message message) {
        return Mono.fromCallable(() -> {
                    OutboxEventRow row = new OutboxEventRow();
                    row.setId(UUID.randomUUID());
                    row.setAggregateType("ORDER");
                    row.setAggregateId(message.key());
                    row.setEventType(message.topic());
                    row.setPayload(Json.of(mapper.writeValueAsString(message.payload())));
                    row.setStatus(OutboxEventRow.NEW);
                    row.setRetryCount(0);
                    row.setCreatedAt(LocalDateTime.now());
                    return row;
                }).onErrorMap(JsonProcessingException.class, IllegalStateException::new)
                .flatMap(template::insert)
                .then();
    }
}
