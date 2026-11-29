package com.pcshop.ordering.domain.order.event;

import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.OrderLine;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Đơn mới ở trạng thái PENDING: inventory cần giữ hàng; có voucher thì ghi một lượt dùng. */
public record OrderPlaced(String orderCode, UUID userId, String customerEmail, String receiverName,
                          List<OrderLine> lines, Money total, String voucherCode, Money discount,
                          LocalDateTime occurredAt) implements OrderEvent {
}
