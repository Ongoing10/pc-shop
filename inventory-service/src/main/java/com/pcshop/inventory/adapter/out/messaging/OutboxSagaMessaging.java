package com.pcshop.inventory.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.events.Events;
import com.pcshop.events.Topics;
import com.pcshop.inventory.application.port.out.SagaMessaging;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Idempotent consumer (processed_events) + transactional outbox của inventory: kết quả giữ hàng thành integration
 * event stock.reserved / stock.reserve-failed (shared-events), ghi cùng transaction, OutboxRelay gửi Kafka sau.
 */
@ApplicationScoped
public class OutboxSagaMessaging implements SagaMessaging {

    private static final String CONSUMER = "inventory-service";

    @Inject
    SagaRepositories.OutboxEventRepository outbox;

    @Inject
    SagaRepositories.ProcessedEventRepository processed;

    @Inject
    ObjectMapper mapper;

    @Override
    public boolean alreadyProcessed(UUID eventId) {
        return processed.findByIdOptional(eventId).isPresent();
    }

    @Override
    public void markProcessed(UUID eventId) {
        ProcessedEventEntity p = new ProcessedEventEntity();
        p.eventId = eventId;
        p.consumer = CONSUMER;
        p.processedAt = LocalDateTime.now();
        processed.persist(p);
    }

    @Override
    public void stockReserved(String orderCode) {
        add(Topics.STOCK_RESERVED, orderCode,
                new Events.StockReserved(UUID.randomUUID(), orderCode, null, Instant.now()));
    }

    @Override
    public void stockReserveFailed(String orderCode, String sku, String reason) {
        add(Topics.STOCK_RESERVE_FAILED, orderCode,
                new Events.StockReserveFailed(UUID.randomUUID(), orderCode, sku, reason, Instant.now()));
    }

    /** aggregate_id = mã đơn (key Kafka, các event của một đơn đi đúng thứ tự). */
    private void add(String topic, String orderCode, Object payload) {
        OutboxEventEntity e = new OutboxEventEntity();
        e.id = UUID.randomUUID();
        e.aggregateType = "ORDER";
        e.aggregateId = orderCode;
        e.eventType = topic;
        try {
            e.payload = mapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
        e.status = OutboxEventEntity.NEW;
        e.createdAt = LocalDateTime.now();
        outbox.persist(e);
    }
}
