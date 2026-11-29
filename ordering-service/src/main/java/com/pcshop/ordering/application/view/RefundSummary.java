package com.pcshop.ordering.application.view;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Dòng danh sách yêu cầu hoàn tiền của trang admin (kèm mã đơn, mã thanh toán). */
public record RefundSummary(Long id, String orderCode, String paymentCode, Integer method, BigDecimal amount,
                            String reason, Integer status, String providerRefundId, LocalDateTime createdAt,
                            LocalDateTime updatedAt) {
}
