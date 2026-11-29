package com.pcshop.notification.application;

import com.pcshop.notification.domain.Notification;

import java.time.Instant;
import java.util.Map;

/** Thông báo trả cho client (API và SSE), JSON giữ đúng tên trường như trước khi chuyển DDD. */
public record NotificationView(String id, String userId, String type, String channel, String title, String content,
                               Map<String, Object> data, boolean isRead, Instant readAt, Integer sendStatus,
                               String sourceEventId, Instant createdAt) {

    public static NotificationView of(Notification n) {
        return new NotificationView(n.id(), n.userId(), n.type(), n.channel(), n.title(), n.content(), n.data(),
                n.read(), n.readAt(), n.sendStatus(), n.sourceEventId(), n.createdAt());
    }
}
