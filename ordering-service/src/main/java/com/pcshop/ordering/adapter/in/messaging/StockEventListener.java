package com.pcshop.ordering.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.events.Events;
import com.pcshop.events.Topics;
import com.pcshop.ordering.application.order.OrderSagaService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Nhận kết quả giữ hàng từ inventory (integration event) và gọi use case Saga. Listener chạy trên thread riêng của
 * Kafka nên block() được; lỗi thì Spring Kafka thử lại (MessagingConfig) rồi chuyển sang topic .DLT.
 */
@Component
public class StockEventListener {

    private final OrderSagaService saga;
    private final ObjectMapper mapper;

    public StockEventListener(OrderSagaService saga, ObjectMapper mapper) {
        this.saga = saga;
        this.mapper = mapper;
    }

    @KafkaListener(topics = Topics.STOCK_RESERVED)
    public void onReserved(String json) throws JsonProcessingException {
        Events.StockReserved event = mapper.readValue(json, Events.StockReserved.class);
        saga.onStockReserved(event.eventId(), event.orderCode()).block();
    }

    @KafkaListener(topics = Topics.STOCK_RESERVE_FAILED)
    public void onReserveFailed(String json) throws JsonProcessingException {
        Events.StockReserveFailed event = mapper.readValue(json, Events.StockReserveFailed.class);
        saga.onStockReserveFailed(event.eventId(), event.orderCode(), event.sku(), event.reason()).block();
    }
}
