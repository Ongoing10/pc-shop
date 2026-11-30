package com.pcshop.ordering.adapter.out.persistence;

import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.view.OrderItemView;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.application.view.StatusHistoryView;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.OrderLine;
import com.pcshop.ordering.domain.order.OrderPricing;
import com.pcshop.ordering.domain.order.OrderStatus;
import com.pcshop.ordering.domain.order.PaymentMethod;
import com.pcshop.ordering.domain.order.PaymentStatus;
import com.pcshop.ordering.domain.order.ShippingInfo;
import com.pcshop.ordering.domain.order.StatusChange;

import java.util.List;

/** Chuyển đổi giữa bảng (row), aggregate Order (domain) và view trả cho client. */
final class OrderMapper {

    private OrderMapper() {
    }

    static Order toDomain(OrderRow r, List<OrderLine> lines) {
        return Order.restore(r.getId(), r.getCode(), r.getUserId(), r.getCustomerEmail(),
                new ShippingInfo(r.getReceiverName(), r.getReceiverPhone(), r.getShippingAddress()),
                // hai cột cho phép null trong DB: coi như COD / chưa thanh toán
                r.getPaymentMethod() == null ? PaymentMethod.COD : PaymentMethod.of(r.getPaymentMethod()),
                OrderPricing.restore(Money.of(r.getSubtotalAmount()), Money.of(r.getDiscountAmount()),
                        Money.of(r.getShippingFee()), Money.of(r.getTotalAmount())),
                r.getVoucherCode(), r.getNote(), r.getPcBuildId(), r.getRequestId(), r.getPlacedAt(), lines,
                OrderStatus.of(r.getStatus()),
                r.getPaymentStatus() == null ? PaymentStatus.UNPAID : PaymentStatus.of(r.getPaymentStatus()),
                r.getCancelReason(), r.getCompletedAt(), r.getVersion());
    }

    static OrderLine toDomain(OrderItemRow i) {
        return new OrderLine(i.getId(), i.getProductId(), i.getSku(), i.getProductName(), i.getProductImageUrl(),
                i.getCategoryCode(), Money.of(i.getUnitPrice()), i.getQuantity(), Money.of(i.getDiscountAmount()),
                Money.of(i.getLineTotal()), i.getWarrantyMonths(), i.getCreatedAt());
    }

    /** Dòng mới cho đơn vừa đặt. */
    static OrderRow newRow(Order o) {
        OrderRow r = new OrderRow();
        r.setCode(o.code());
        r.setUserId(o.userId());
        r.setPaymentMethod(o.paymentMethod().code());
        r.setSubtotalAmount(o.pricing().subtotal().amount());
        r.setDiscountAmount(o.pricing().discount().amount());
        r.setShippingFee(o.pricing().shippingFee().amount());
        r.setTotalAmount(o.pricing().total().amount());
        r.setVoucherCode(o.voucherCode());
        r.setCustomerEmail(o.customerEmail());
        r.setReceiverName(o.shipping().receiverName());
        r.setReceiverPhone(o.shipping().receiverPhone());
        r.setShippingAddress(o.shipping().address());
        r.setNote(o.note());
        r.setPcBuildId(o.pcBuildId());
        r.setPlacedAt(o.placedAt());
        r.setRequestId(o.requestId());
        copyMutable(o, r);
        return r;
    }

    /** Các trường aggregate được phép đổi sau khi đặt (trạng thái, tiền, lý do hủy, ngày hoàn tất). */
    static void copyMutable(Order o, OrderRow r) {
        r.setStatus(o.status().code());
        r.setPaymentStatus(o.paymentStatus().code());
        r.setCancelReason(o.cancelReason());
        r.setCompletedAt(o.completedAt());
    }

    static OrderItemRow newItemRow(Long orderId, OrderLine l) {
        OrderItemRow i = new OrderItemRow();
        i.setOrderId(orderId);
        i.setProductId(l.productId());
        i.setSku(l.sku());
        i.setProductName(l.productName());
        i.setProductImageUrl(l.productImageUrl());
        i.setCategoryCode(l.categoryCode());
        i.setUnitPrice(l.unitPrice().amount());
        i.setQuantity(l.quantity());
        i.setDiscountAmount(l.discount().amount());
        i.setLineTotal(l.lineTotal().amount());
        i.setWarrantyMonths(l.warrantyMonths());
        i.setCreatedAt(l.createdAt());
        return i;
    }

    static OrderStatusHistoryRow historyRow(Long orderId, StatusChange c) {
        OrderStatusHistoryRow h = new OrderStatusHistoryRow();
        h.setOrderId(orderId);
        h.setFromStatus(c.from() == null ? null : c.from().code());
        h.setToStatus(c.to().code());
        h.setReason(c.reason());
        h.setCreatedBy(c.actor());
        h.setCreatedAt(c.at());
        return h;
    }

    static OrderView toView(OrderRow r) {
        return new OrderView(r.getCreatedBy(), r.getCreatedAt(), r.getUpdatedBy(), r.getUpdatedAt(), r.getId(),
                r.getCode(), r.getUserId(), r.getStatus(), r.getPaymentMethod(), r.getPaymentStatus(),
                r.getSubtotalAmount(), r.getDiscountAmount(), r.getShippingFee(), r.getTotalAmount(),
                r.getVoucherCode(), r.getCustomerEmail(), r.getReceiverName(), r.getReceiverPhone(),
                r.getShippingAddress(), r.getNote(), r.getPcBuildId(), r.getCancelReason(), r.getPlacedAt(),
                r.getCompletedAt(), r.getVersion());
    }

    static OrderItemView toView(OrderItemRow i) {
        return new OrderItemView(i.getId(), i.getOrderId(), i.getProductId(), i.getSku(), i.getProductName(),
                i.getProductImageUrl(), i.getCategoryCode(), i.getUnitPrice(), i.getQuantity(), i.getDiscountAmount(),
                i.getLineTotal(), i.getWarrantyMonths(), i.getCreatedAt());
    }

    static StatusHistoryView toView(OrderStatusHistoryRow h) {
        return new StatusHistoryView(h.getId(), h.getOrderId(), h.getFromStatus(), h.getToStatus(), h.getReason(),
                h.getCreatedBy(), h.getCreatedAt());
    }
}
