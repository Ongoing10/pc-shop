package com.pcshop.ordering.domain.order.event;

import java.time.LocalDateTime;

/**
 * Bù trừ của Saga: inventory báo đã giữ hàng cho một đơn ĐÃ HỦY trước đó, phải báo hủy lại để inventory nhả hàng.
 * Không phải lần đổi trạng thái mới (đơn vẫn CANCELLED), nên không trả voucher hay hoàn tiền lần nữa.
 */
public record CancellationReasserted(String orderCode, String reason, LocalDateTime occurredAt) implements OrderEvent {
}
