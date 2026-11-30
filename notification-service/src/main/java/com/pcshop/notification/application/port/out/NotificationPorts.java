package com.pcshop.notification.application.port.out;

import com.pcshop.contracts.PageResponse;
import com.pcshop.notification.domain.Notification;

import java.time.Instant;
import java.util.Optional;

/** Port của notification-service. */
public final class NotificationPorts {

    private NotificationPorts() {
    }

    public interface NotificationRepository {

        /** Lưu thông báo mới (trả bản đã có id); rỗng nếu thông báo của cùng sự kiện nguồn đã có (event giao lại). */
        Optional<Notification> insertIfNew(Notification notification);

        Optional<Notification> findOwned(String id, String userId);

        void save(Notification notification);

        /** Mới nhất trước. */
        PageResponse<Notification> byUser(String userId, int page, int size);

        long countUnread(String userId);

        /** Đánh dấu đã đọc mọi thông báo chưa đọc của user; trả số đã đổi. */
        long markAllRead(String userId, Instant now);
    }

    /** Đẩy thông báo mới tới các kết nối đang mở của chủ thông báo (realtime). */
    public interface NotificationPush {

        void push(Notification notification);
    }

    /** Email báo trạng thái đơn; adapter tự quyết có gửi không (bật/tắt, trạng thái nào, tin quá cũ). */
    public interface OrderStatusMailer {

        void send(String email, String customerName, String orderCode, int status, String title, String content,
                  Instant occurredAt);
    }
}
