package com.pcshop.catalog.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.catalog.application.SalesFeedbackService;
import com.pcshop.events.Events;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

import java.util.List;

/** Số đã bán từ event đơn hàng: order.completed cộng, order.returned (trả sau khi hoàn tất) trừ. */
@ApplicationScoped
public class SoldCountConsumer {

    @Inject
    SalesFeedbackService feedback;

    @Inject
    ObjectMapper mapper;

    @Incoming("order-completed")
    @Blocking
    public void onCompleted(String json) throws JsonProcessingException {
        Events.OrderCompleted event = mapper.readValue(json, Events.OrderCompleted.class);
        feedback.recordSales(event.eventId(), lines(event.items()), 1);
    }

    @Incoming("order-returned")
    @Blocking
    public void onReturned(String json) throws JsonProcessingException {
        Events.OrderReturned event = mapper.readValue(json, Events.OrderReturned.class);
        feedback.recordSales(event.eventId(), lines(event.items()), -1);
    }

    private static List<SalesFeedbackService.Line> lines(List<Events.OrderItem> items) {
        return items.stream().map(i -> new SalesFeedbackService.Line(i.sku(), i.quantity())).toList();
    }
}
