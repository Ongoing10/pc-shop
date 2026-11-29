package com.pcshop.notification.application;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.PageResponse;
import com.pcshop.notification.application.port.out.NotificationPorts.NotificationPush;
import com.pcshop.notification.application.port.out.NotificationPorts.NotificationRepository;
import com.pcshop.notification.application.port.out.NotificationPorts.OrderStatusMailer;
import com.pcshop.notification.domain.Notification;
import com.pcshop.notification.domain.NotificationTemplates;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Use case thông báo: sinh từ sự kiện của context khác (đơn đổi trạng thái, cửa hàng trả lời review), đẩy realtime
 * và (với đơn hàng) gửi email; người dùng xem / đánh dấu đã đọc thông báo của chính mình.
 */
@ApplicationScoped
public class NotificationService {

    @Inject
    NotificationRepository notifications;

    @Inject
    NotificationPush push;

    @Inject
    OrderStatusMailer mailer;

    public void orderStatusChanged(String eventId, String userId, String email, String customerName, String orderCode,
                                   int toStatus, String reason, BigDecimal total, Instant occurredAt) {
        Optional<NotificationTemplates.Message> message = NotificationTemplates.orderStatus(orderCode, toStatus, reason,
                total);
        if (message.isEmpty() || userId == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order_code", orderCode);
        data.put("status", toStatus);
        if (create(eventId, userId, message.get(), data, occurredAt)) {
            mailer.send(email, customerName, orderCode, toStatus, message.get().title(), message.get().content(),
                    occurredAt);
        }
    }

    public void reviewReplied(String eventId, String userId, String reviewId, String sku, String productId,
                              String reply, Instant occurredAt) {
        if (userId == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("review_id", reviewId);
        data.put("sku", sku);
        data.put("product_id", productId);
        create(eventId, userId, NotificationTemplates.reviewReply(reply), data, occurredAt);
    }

    public PageResponse<Notification> mine(String userId, int page, int size) {
        return notifications.byUser(userId, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    public long unreadCount(String userId) {
        return notifications.countUnread(userId);
    }

    public Notification markRead(String userId, String id) {
        Notification n = notifications.findOwned(id, userId).orElseThrow(() -> BusinessException.notFound("thông báo", id));
        if (n.markRead(Instant.now())) {
            notifications.save(n);
        }
        return n;
    }

    public long markAllRead(String userId) {
        return notifications.markAllRead(userId, Instant.now());
    }

    /** Lưu và đẩy realtime; false nếu thông báo của event này đã có (event giao lại). */
    private boolean create(String eventId, String userId, NotificationTemplates.Message message,
                           Map<String, Object> data, Instant at) {
        Notification n = Notification.inApp(userId, message, data, eventId, at == null ? Instant.now() : at);
        Optional<Notification> saved = notifications.insertIfNew(n);
        saved.ifPresent(push::push);
        return saved.isPresent();
    }
}
