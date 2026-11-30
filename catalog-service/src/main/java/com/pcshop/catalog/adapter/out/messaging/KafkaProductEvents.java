package com.pcshop.catalog.adapter.out.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.catalog.application.port.out.ProductEventPublisher;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.events.Events;
import com.pcshop.events.Topics;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.kafka.api.OutgoingKafkaRecordMetadata;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.UUID;

/**
 * Integration event product.updated / product.hidden cho ai-service. Mongo standalone không có transaction nên
 * không làm outbox: gửi thẳng, KHÔNG chờ broker và không làm hỏng thao tác của admin nếu Kafka lỗi (chỉ ghi log).
 * Event bị lỡ thì bù bằng POST /admin/knowledge/sync-products ở ai-service.
 * Key = SKU để các event của cùng sản phẩm vào cùng partition, giữ thứ tự.
 */
@ApplicationScoped
public class KafkaProductEvents implements ProductEventPublisher {

    private static final Logger LOG = Logger.getLogger(KafkaProductEvents.class);

    @Inject
    @Channel("product-events")
    MutinyEmitter<String> emitter;

    @Inject
    ObjectMapper mapper;

    @Override
    public void contentChanged(Product p) {
        if (p.isActive()) {
            send(Topics.PRODUCT_UPDATED, p.sku(),
                    new Events.ProductUpdated(UUID.randomUUID(), p.id(), p.sku(), Instant.now()));
        }
    }

    @Override
    public void withdrawn(Product p) {
        send(Topics.PRODUCT_HIDDEN, p.sku(), new Events.ProductHidden(UUID.randomUUID(), p.id(), p.sku(), Instant.now()));
    }

    private void send(String topic, String key, Object event) {
        String payload;
        try {
            payload = mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        emitter.sendMessage(Message.of(payload).addMetadata(OutgoingKafkaRecordMetadata.<String>builder()
                        .withTopic(topic)
                        .withKey(key)
                        .build()))
                .subscribe().with(
                        ignored -> LOG.debugf("Đã gửi %s cho %s", topic, key),
                        e -> LOG.warnf("Không gửi được %s cho %s (ai-service cần sync-products): %s", topic, key, e.toString()));
    }
}
