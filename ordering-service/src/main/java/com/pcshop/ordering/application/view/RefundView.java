package com.pcshop.ordering.application.view;

import com.pcshop.ordering.domain.payment.Refund;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Yêu cầu hoàn tiền trả cho client sau khi đánh dấu đã hoàn. status: 1 chờ hoàn, 2 đã hoàn. */
public record RefundView(Long id, Long paymentId, BigDecimal amount, String reason, Integer status,
                         String providerRefundId, UUID createdBy, LocalDateTime createdAt, LocalDateTime updatedAt) {

    public static RefundView of(Refund r) {
        return new RefundView(r.id(), r.paymentId(), r.amount().amount(), r.reason(), r.status().code(),
                r.providerRefundId(), r.createdBy(), r.createdAt(), r.updatedAt());
    }
}
