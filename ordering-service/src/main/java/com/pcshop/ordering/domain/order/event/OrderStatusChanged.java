package com.pcshop.ordering.domain.order.event;

import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.OrderLine;
import com.pcshop.ordering.domain.order.OrderStatus;
import com.pcshop.ordering.domain.order.PaymentMethod;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Đơn đã chuyển trạng thái {@code from} → {@code to}.
 *
 * @param actor null = hệ thống (Saga, job hủy quá hạn, cổng thanh toán)
 * @param paid  đơn đã thu tiền (sau lần chuyển này): hủy/trả hàng thì phải hoàn tiền
 */
public record OrderStatusChanged(String orderCode, UUID userId, String customerEmail, String receiverName,
                                 OrderStatus from, OrderStatus to, String reason, UUID actor, Money total,
                                 PaymentMethod paymentMethod, boolean paid, List<OrderLine> lines,
                                 LocalDateTime occurredAt) implements OrderEvent {
}
