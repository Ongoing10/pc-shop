package com.pcshop.ordering.application.view;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một lần thanh toán trả cho client (không kèm dữ liệu thô của cổng). */
public record PaymentView(Long id, Long orderId, String paymentCode, Integer method, BigDecimal amount, Integer status,
                          String providerTransactionId, String bankCode, LocalDateTime paidAt,
                          LocalDateTime expiredAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
}
