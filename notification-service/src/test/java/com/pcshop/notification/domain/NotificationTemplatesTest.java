package com.pcshop.notification.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationTemplatesTest {

    @Test
    void pendingOrderIsNotAnnounced() {
        assertThat(NotificationTemplates.orderStatus("DH1", 1, null, BigDecimal.TEN)).isEmpty();
    }

    @Test
    void paidOrderIsPaymentNotification() {
        var m = NotificationTemplates.orderStatus("DH1", 3, null, new BigDecimal("1500000")).orElseThrow();
        assertThat(m.type()).isEqualTo("PAYMENT");
        assertThat(m.content()).contains("DH1").contains("1.500.000đ");
    }

    @Test
    void cancelReasonIsAppended() {
        assertThat(NotificationTemplates.orderStatus("DH1", 7, "Hết hàng", null).orElseThrow().content())
                .endsWith(": Hết hàng");
        assertThat(NotificationTemplates.orderStatus("DH1", 7, " ", null).orElseThrow().content()).endsWith("hủy.");
    }

    @Test
    void longReplyIsShortened() {
        assertThat(NotificationTemplates.reviewReply("x".repeat(300)).content()).hasSize(201);
    }

    @Test
    void markReadOnlyOnce() {
        Notification n = Notification.inApp("u1", NotificationTemplates.reviewReply("ok"), Map.of(), "e1", Instant.EPOCH);
        assertThat(n.markRead(Instant.EPOCH)).isTrue();
        assertThat(n.markRead(Instant.EPOCH)).isFalse();
    }
}
