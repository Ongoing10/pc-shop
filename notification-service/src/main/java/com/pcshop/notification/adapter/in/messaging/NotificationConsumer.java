package com.pcshop.notification.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.events.Events;
import com.pcshop.notification.application.NotificationService;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

/**
 * Nhận integration event: đơn đổi trạng thái (order.status-changed), cửa hàng trả lời review (review.replied).
 * eventId làm source_event_id (unique) nên event giao lại không tạo thông báo trùng.
 */
@ApplicationScoped
public class NotificationConsumer {

    @Inject
    NotificationService notifications;

    @Inject
    ObjectMapper mapper;

    @Incoming("order-status-changed")
    @Blocking
    public void onOrderStatusChanged(String json) throws JsonProcessingException {
        Events.OrderStatusChanged e = mapper.readValue(json, Events.OrderStatusChanged.class);
        notifications.orderStatusChanged(e.eventId().toString(), e.userId() == null ? null : e.userId().toString(),
                e.customerEmail(), e.customerName(), e.orderCode(), e.toStatus(), e.reason(), e.totalAmount(),
                e.occurredAt());
    }

    @Incoming("review-replied")
    @Blocking
    public void onReviewReplied(String json) throws JsonProcessingException {
        Events.ReviewReplied e = mapper.readValue(json, Events.ReviewReplied.class);
        notifications.reviewReplied(e.eventId().toString(), e.userId() == null ? null : e.userId().toString(),
                e.reviewId(), e.sku(), e.productId(), e.reply(), e.occurredAt());
    }
}
