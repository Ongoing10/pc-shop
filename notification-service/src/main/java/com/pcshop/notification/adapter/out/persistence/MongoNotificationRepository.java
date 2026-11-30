package com.pcshop.notification.adapter.out.persistence;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.pcshop.contracts.PageResponse;
import com.pcshop.notification.application.port.out.NotificationPorts.NotificationRepository;
import com.pcshop.notification.domain.Notification;
import io.quarkus.mongodb.panache.PanacheQuery;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;
import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** Aggregate Notification trên collection notifications (source_event_id unique: chống tạo trùng). */
@ApplicationScoped
public class MongoNotificationRepository implements NotificationRepository {

    @Inject
    NotificationDocumentRepository rows;

    @Override
    public Optional<Notification> insertIfNew(Notification n) {
        NotificationDocument d = new NotificationDocument();
        d.userId = n.userId();
        d.type = n.type();
        d.channel = n.channel();
        d.title = n.title();
        d.content = n.content();
        d.data = n.data() == null ? null : new Document(n.data());
        d.isRead = n.read();
        d.readAt = n.readAt();
        d.sendStatus = n.sendStatus();
        d.sourceEventId = n.sourceEventId();
        d.createdAt = n.createdAt();
        try {
            rows.persist(d);
        } catch (MongoWriteException ex) {
            if (ex.getError().getCategory() != ErrorCategory.DUPLICATE_KEY) {
                throw ex;
            }
            return Optional.empty();
        }
        return Optional.of(toDomain(d));
    }

    @Override
    public Optional<Notification> findOwned(String id, String userId) {
        if (!ObjectId.isValid(id)) {
            return Optional.empty();
        }
        return rows.findOwned(new ObjectId(id), userId).map(MongoNotificationRepository::toDomain);
    }

    @Override
    public void save(Notification n) {
        NotificationDocument d = rows.findById(new ObjectId(n.id()));
        d.isRead = n.read();
        d.readAt = n.readAt();
        rows.update(d);
    }

    @Override
    public PageResponse<Notification> byUser(String userId, int page, int size) {
        PanacheQuery<NotificationDocument> query = rows.byUser(userId);
        List<Notification> content = query.page(Page.of(page, size)).list().stream()
                .map(MongoNotificationRepository::toDomain).toList();
        return PageResponse.of(content, page, size, query.count());
    }

    @Override
    public long countUnread(String userId) {
        return rows.countUnread(userId);
    }

    @Override
    public long markAllRead(String userId, Instant now) {
        return rows.markAllRead(userId, now);
    }

    static Notification toDomain(NotificationDocument d) {
        return Notification.restore(d.id == null ? null : d.id.toHexString(), d.userId, d.type, d.channel, d.title,
                d.content, d.data == null ? null : new LinkedHashMap<>(d.data), d.isRead, d.readAt, d.sendStatus,
                d.sourceEventId, d.createdAt);
    }
}
