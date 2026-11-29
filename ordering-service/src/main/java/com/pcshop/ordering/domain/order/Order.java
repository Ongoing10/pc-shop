package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.event.CancellationReasserted;
import com.pcshop.ordering.domain.order.event.OrderEvent;
import com.pcshop.ordering.domain.order.event.OrderPlaced;
import com.pcshop.ordering.domain.order.event.OrderStatusChanged;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Aggregate root đơn hàng: gốc của các dòng đơn ({@link OrderLine}) và lịch sử trạng thái ({@link StatusChange}).
 * Mọi thay đổi đi qua method của lớp này, nơi giữ các quy tắc: luồng trạng thái, ai được chuyển, khi nào được hủy.
 * Mỗi thay đổi ghi lại domain event ({@link #pullEvents}); application lưu đơn rồi xử lý event trong CÙNG transaction.
 * KHÔNG BAO GIỜ XÓA: hủy đơn = trạng thái CANCELLED.
 */
public final class Order {

    private final Long id;
    private final String code;
    private final UUID userId;
    private final String customerEmail;
    private final ShippingInfo shipping;
    private final PaymentMethod paymentMethod;
    private final OrderPricing pricing;
    private final String voucherCode;
    private final String note;
    private final String pcBuildId;
    private final String requestId;
    private final LocalDateTime placedAt;
    private final List<OrderLine> lines;
    private final Long version;

    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private String cancelReason;
    private LocalDateTime completedAt;

    private final List<StatusChange> newStatusChanges = new ArrayList<>();
    private final List<OrderEvent> events = new ArrayList<>();

    private Order(Long id, String code, UUID userId, String customerEmail, ShippingInfo shipping,
                  PaymentMethod paymentMethod, OrderPricing pricing, String voucherCode, String note, String pcBuildId,
                  String requestId, LocalDateTime placedAt, List<OrderLine> lines, OrderStatus status,
                  PaymentStatus paymentStatus, String cancelReason, LocalDateTime completedAt, Long version) {
        this.id = id;
        this.code = code;
        this.userId = userId;
        this.customerEmail = customerEmail;
        this.shipping = shipping;
        this.paymentMethod = paymentMethod;
        this.pricing = pricing;
        this.voucherCode = voucherCode;
        this.note = note;
        this.pcBuildId = pcBuildId;
        this.requestId = requestId;
        this.placedAt = placedAt;
        this.lines = List.copyOf(lines);
        this.status = status;
        this.paymentStatus = paymentStatus;
        this.cancelReason = cancelReason;
        this.completedAt = completedAt;
        this.version = version;
    }

    /**
     * Đặt đơn mới (PENDING, chưa thanh toán). Inventory nhận {@link OrderPlaced} để giữ hàng.
     *
     * @param requestId Idempotency-Key của request (có thể null), chống đặt trùng
     */
    public static Order place(String code, UUID userId, String customerEmail, ShippingInfo shipping,
                              PaymentMethod paymentMethod, List<OrderLine> lines, OrderPricing pricing,
                              String voucherCode, String note, String requestId, LocalDateTime now) {
        if (lines.isEmpty()) {
            throw DomainException.rule("Đơn hàng phải có ít nhất 1 sản phẩm");
        }
        if (shipping == null) {
            throw DomainException.rule("Chưa chọn địa chỉ giao hàng");
        }
        pricing.checkMatches(lines);
        Order order = new Order(null, code, userId, customerEmail, shipping, paymentMethod, pricing,
                voucherCode, note == null || note.isBlank() ? null : note.trim(), null, requestId, now, lines,
                OrderStatus.PENDING, PaymentStatus.UNPAID, null, null, null);
        order.newStatusChanges.add(new StatusChange(null, OrderStatus.PENDING, "Đặt hàng", userId, now));
        order.events.add(new OrderPlaced(code, userId, customerEmail, shipping.receiverName(), order.lines,
                pricing.total(), voucherCode, pricing.discount(), now));
        return order;
    }

    /** Dựng lại đơn đã lưu (adapter persistence), không kiểm tra lại quy tắc lúc đặt. */
    public static Order restore(Long id, String code, UUID userId, String customerEmail, ShippingInfo shipping,
                                PaymentMethod paymentMethod, OrderPricing pricing, String voucherCode, String note,
                                String pcBuildId, String requestId, LocalDateTime placedAt, List<OrderLine> lines,
                                OrderStatus status, PaymentStatus paymentStatus, String cancelReason,
                                LocalDateTime completedAt, Long version) {
        return new Order(id, code, userId, customerEmail, shipping, paymentMethod, pricing, voucherCode, note,
                pcBuildId, requestId, placedAt, lines, status, paymentStatus, cancelReason, completedAt, version);
    }

    // ------------------------------------------------------------------ Saga (actor = hệ thống)

    /**
     * Inventory đã giữ đủ hàng: COD → CONFIRMED, online → AWAITING_PAYMENT. Đơn đã bị hủy trong lúc chờ thì
     * báo hủy lại để inventory nhả hàng ({@link CancellationReasserted}).
     *
     * @return false nếu đơn ở trạng thái khác (event đến muộn / lặp), không làm gì
     */
    public boolean stockReserved(LocalDateTime now) {
        if (status == OrderStatus.PENDING) {
            if (paymentMethod.isOnline()) {
                transition(OrderStatus.AWAITING_PAYMENT, "Đã giữ hàng, chờ thanh toán", null, now);
            } else {
                transition(OrderStatus.CONFIRMED, "Đã giữ hàng, chờ giao", null, now);
            }
            return true;
        }
        if (status == OrderStatus.CANCELLED) {
            events.add(new CancellationReasserted(code, cancelReason, now));
            return true;
        }
        return false;
    }

    /** Inventory không giữ được hàng: hủy đơn (inventory chưa giữ gì nên không cần bù trừ). false nếu đơn không còn PENDING. */
    public boolean stockReserveFailed(String reason, LocalDateTime now) {
        if (status != OrderStatus.PENDING) {
            return false;
        }
        transition(OrderStatus.CANCELLED, reason, null, now);
        return true;
    }

    /** Hết hạn thanh toán online. false nếu đơn đã đổi trạng thái trong lúc đó (đã trả tiền / đã hủy). */
    public boolean expireUnpaid(LocalDateTime now) {
        if (status != OrderStatus.AWAITING_PAYMENT) {
            return false;
        }
        transition(OrderStatus.CANCELLED, "Quá hạn thanh toán", null, now);
        return true;
    }

    /** Cổng thanh toán báo thành công: AWAITING_PAYMENT → PAID. */
    public void markPaid(String reason, LocalDateTime now) {
        if (status != OrderStatus.AWAITING_PAYMENT) {
            throw DomainException.rule("Đơn " + code + " không ở trạng thái chờ thanh toán");
        }
        transition(OrderStatus.PAID, reason, null, now);
    }

    public boolean isAwaitingPayment() {
        return status == OrderStatus.AWAITING_PAYMENT;
    }

    // ------------------------------------------------------------------ Khách hàng

    /** Khách tự hủy khi đơn chưa giao và chưa thanh toán (đã trả tiền thì phải liên hệ cửa hàng để hoàn tiền). */
    public void cancelByCustomer(UUID actor, String reason, LocalDateTime now) {
        requireOwner(actor);
        if (status == OrderStatus.CANCELLED) {
            throw DomainException.rule("Đơn đã bị hủy trước đó");
        }
        if (!status.customerCancellable() || paymentStatus == PaymentStatus.PAID) {
            throw DomainException.rule("Đơn đã thanh toán hoặc đang giao, không thể tự hủy. Vui lòng liên hệ cửa hàng");
        }
        transition(OrderStatus.CANCELLED, reason, actor, now);
    }

    /**
     * Kiểm tra chủ đơn được bắt đầu thanh toán online ngay lúc này.
     *
     * @return hạn thanh toán (giờ đặt + {@code timeout})
     */
    public LocalDateTime checkPayableBy(UUID user, LocalDateTime now, Duration timeout) {
        requireOwner(user);
        if (!paymentMethod.isOnline()) {
            throw DomainException.rule("Đơn thanh toán khi nhận hàng (COD)");
        }
        if (status != OrderStatus.AWAITING_PAYMENT) {
            throw DomainException.rule("Đơn không ở trạng thái chờ thanh toán");
        }
        LocalDateTime expiresAt = placedAt.plus(timeout);
        if (now.isAfter(expiresAt)) {
            throw DomainException.rule("Đơn đã quá hạn thanh toán");
        }
        return expiresAt;
    }

    private void requireOwner(UUID user) {
        if (!userId.equals(user)) {
            throw DomainException.forbidden("Đây không phải đơn của bạn");
        }
    }

    // ------------------------------------------------------------------ Nhân viên

    /** Kiểm tra trước (API hàng loạt gom lỗi từng đơn rồi mới đổi). */
    public void checkStaffTransition(OrderStatus to, String reason) {
        if (!status.staffCanTransitionTo(to)) {
            throw DomainException.rule("Không thể chuyển đơn từ trạng thái " + status.code() + " sang " + to.code());
        }
        if (to.requiresReason() && (reason == null || reason.isBlank())) {
            throw DomainException.rule("Hủy/trả hàng phải có lý do");
        }
    }

    /** Nhân viên đổi trạng thái theo luồng hợp lệ ({@link OrderStatus#staffCanTransitionTo}). */
    public void changeStatusByStaff(OrderStatus to, String reason, UUID actor, LocalDateTime now) {
        checkStaffTransition(to, reason);
        transition(to, reason, actor, now);
    }

    /** Đã hoàn hết tiền (không còn lần thanh toán thành công nào). */
    public void markRefunded() {
        paymentStatus = PaymentStatus.REFUNDED;
    }

    // ------------------------------------------------------------------

    private void transition(OrderStatus to, String reason, UUID actor, LocalDateTime now) {
        if (!status.canTransitionTo(to)) {
            throw DomainException.rule("Không thể chuyển đơn từ trạng thái " + status.code() + " sang " + to.code());
        }
        OrderStatus from = status;
        status = to;
        switch (to) {
            case CANCELLED -> cancelReason = reason;
            case PAID -> paymentStatus = PaymentStatus.PAID;
            case COMPLETED -> {
                completedAt = now;
                if (paymentMethod == PaymentMethod.COD) {
                    paymentStatus = PaymentStatus.PAID;   // COD: giao xong là đã thu tiền
                }
            }
            default -> {
            }
        }
        newStatusChanges.add(new StatusChange(from, to, reason, actor, now));
        events.add(new OrderStatusChanged(code, userId, customerEmail, shipping.receiverName(), from, to, reason,
                actor, pricing.total(), paymentMethod, paymentStatus == PaymentStatus.PAID, lines, now));
    }

    /** Lấy và xóa các domain event đã ghi (application gọi sau khi lưu đơn). */
    public List<OrderEvent> pullEvents() {
        List<OrderEvent> copy = List.copyOf(events);
        events.clear();
        return copy;
    }

    /** Lần đổi trạng thái chưa lưu, adapter persistence ghi vào lịch sử cùng lúc lưu đơn. */
    public List<StatusChange> newStatusChanges() {
        return List.copyOf(newStatusChanges);
    }

    public Long id() { return id; }
    public String code() { return code; }
    public UUID userId() { return userId; }
    public String customerEmail() { return customerEmail; }
    public ShippingInfo shipping() { return shipping; }
    public PaymentMethod paymentMethod() { return paymentMethod; }
    public OrderPricing pricing() { return pricing; }
    public String voucherCode() { return voucherCode; }
    public String note() { return note; }
    public String pcBuildId() { return pcBuildId; }
    public String requestId() { return requestId; }
    public LocalDateTime placedAt() { return placedAt; }
    public List<OrderLine> lines() { return lines; }
    public OrderStatus status() { return status; }
    public PaymentStatus paymentStatus() { return paymentStatus; }
    public String cancelReason() { return cancelReason; }
    public LocalDateTime completedAt() { return completedAt; }
    public Long version() { return version; }
    public Money total() { return pricing.total(); }
}
