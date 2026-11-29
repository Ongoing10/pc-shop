package com.pcshop.ordering.application.view;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Đơn hàng trả cho client (JSON giữ đúng tên và thứ tự trường như trước khi chuyển DDD: 4 cột audit đứng đầu).
 * status / paymentMethod / paymentStatus là mã số (xem OrderStatus, PaymentMethod, PaymentStatus).
 */
public record OrderView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt,
                        Long id, String code, UUID userId, Integer status, Integer paymentMethod, Integer paymentStatus,
                        BigDecimal subtotalAmount, BigDecimal discountAmount, BigDecimal shippingFee,
                        BigDecimal totalAmount, String voucherCode, String customerEmail, String receiverName,
                        String receiverPhone, String shippingAddress, String note, String pcBuildId,
                        String cancelReason, LocalDateTime placedAt, LocalDateTime completedAt, Long version) {
}
