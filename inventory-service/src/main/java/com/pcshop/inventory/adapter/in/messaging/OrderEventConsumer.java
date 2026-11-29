package com.pcshop.inventory.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.events.Events;
import com.pcshop.inventory.application.StockSagaService;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

/**
 * Nhận event đơn hàng từ ordering (integration event, cấu hình channel trong application.properties) và gọi use case
 * Saga. Mỗi channel xử lý tuần tự trên worker thread; ném lỗi thì message chuyển sang topic dead-letter.
 */
@ApplicationScoped
public class OrderEventConsumer {

    @Inject
    StockSagaService saga;

    @Inject
    ObjectMapper mapper;

    @Incoming("order-created")
    @Blocking
    public void onCreated(String json) throws JsonProcessingException {
        Events.OrderCreated event = mapper.readValue(json, Events.OrderCreated.class);
        saga.reserve(event.eventId(), event.orderCode(), event.items().stream()
                .map(i -> new StockSagaService.Line(i.sku(), i.quantity()))
                .toList());
    }

    @Incoming("order-cancelled")
    @Blocking
    public void onCancelled(String json) throws JsonProcessingException {
        Events.OrderCancelled event = mapper.readValue(json, Events.OrderCancelled.class);
        saga.release(event.eventId(), event.orderCode());
    }

    @Incoming("order-shipped")
    @Blocking
    public void onShipped(String json) throws JsonProcessingException {
        Events.OrderShipped event = mapper.readValue(json, Events.OrderShipped.class);
        saga.ship(event.eventId(), event.orderCode());
    }
}
