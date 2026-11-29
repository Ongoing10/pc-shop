package com.pcshop.notification.domain;

import java.time.Instant;
import java.util.Map;

/**
 * Aggregate thông báo trong ứng dụng của một user. Sinh từ event của context khác; {@code sourceEventId} chống tạo
 * trùng khi event được giao lại. Tự xóa sau 90 ngày (TTL ở kho lưu). {@code id} null khi chưa lưu.
 */
public final class Notification {

    /** Đã gửi (thông báo trong ứng dụng hiện ngay khi lưu). */
    public static final int SENT = 2;

    private final String id;
    private final String userId;
    /** ORDER_STATUS, PAYMENT, PROMOTION, STOCK_BACK, REVIEW_REPLY */
    private final String type;
    /** IN_APP, EMAIL */
    private final String channel;
    private final String title;
    private final String content;
    /** Dữ liệu điều hướng, vd {"order_code": "DH..."} */
    private final Map<String, Object> data;
    private boolean read;
    private Instant readAt;
    private final Integer sendStatus;
    private final String sourceEventId;
    private final Instant createdAt;

    private Notification(String id, String userId, String type, String channel, String title, String content,
                         Map<String, Object> data, boolean read, Instant readAt, Integer sendStatus,
                         String sourceEventId, Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.type = type;
        this.channel = channel;
        this.title = title;
        this.content = content;
        this.data = data;
        this.read = read;
        this.readAt = readAt;
        this.sendStatus = sendStatus;
        this.sourceEventId = sourceEventId;
        this.createdAt = createdAt;
    }

    /** Thông báo trong ứng dụng, chưa đọc. */
    public static Notification inApp(String userId, NotificationTemplates.Message message, Map<String, Object> data,
                                     String sourceEventId, Instant at) {
        return new Notification(null, userId, message.type(), "IN_APP", message.title(), message.content(), data,
                false, null, SENT, sourceEventId, at);
    }

    public static Notification restore(String id, String userId, String type, String channel, String title,
                                       String content, Map<String, Object> data, boolean read, Instant readAt,
                                       Integer sendStatus, String sourceEventId, Instant createdAt) {
        return new Notification(id, userId, type, channel, title, content, data, read, readAt, sendStatus,
                sourceEventId, createdAt);
    }

    /** @return false nếu đã đọc từ trước (không đổi gì) */
    public boolean markRead(Instant now) {
        if (read) {
            return false;
        }
        read = true;
        readAt = now;
        return true;
    }

    public String id() { return id; }
    public String userId() { return userId; }
    public String type() { return type; }
    public String channel() { return channel; }
    public String title() { return title; }
    public String content() { return content; }
    public Map<String, Object> data() { return data; }
    public boolean read() { return read; }
    public Instant readAt() { return readAt; }
    public Integer sendStatus() { return sendStatus; }
    public String sourceEventId() { return sourceEventId; }
    public Instant createdAt() { return createdAt; }
}
