package com.pcshop.ordering.domain.voucher;

import com.pcshop.kernel.Money;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một lượt dùng voucher của một đơn (ghi khi đặt hàng, xóa khi đơn bị hủy để trả lượt). */
public record VoucherUsage(Long id, Long voucherId, Long orderId, UUID userId, Money discount, LocalDateTime createdAt) {
}
