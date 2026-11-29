package com.pcshop.ordering.application.order;

import com.pcshop.ordering.application.payment.PaymentLedger;
import com.pcshop.ordering.application.port.out.EventPublisher;
import com.pcshop.ordering.application.voucher.VoucherAppService;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.PaymentMethod;
import com.pcshop.ordering.domain.order.event.CancellationReasserted;
import com.pcshop.ordering.domain.order.event.OrderEvent;
import com.pcshop.ordering.domain.order.event.OrderPlaced;
import com.pcshop.ordering.domain.order.event.OrderStatusChanged;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Tác dụng phụ trong ordering của các domain event của đơn (chạy trong CÙNG transaction đã lưu đơn), sau đó gửi event
 * ra ngoài qua {@link EventPublisher} (outbox):
 * <ul>
 *   <li>Đặt hàng: ghi một lượt dùng voucher</li>
 *   <li>CANCELLED: trả lượt voucher, các lần thanh toán đang chờ hết hạn, đã thu tiền thì tạo yêu cầu hoàn tiền</li>
 *   <li>PAID do nhân viên chuyển tay: ghi Payment (MANUAL-mã đơn) để sau này hoàn tiền được</li>
 *   <li>COMPLETED: COD ghi Payment đã thu</li>
 *   <li>RETURNED: đã thu tiền thì tạo yêu cầu hoàn tiền. Kho KHÔNG tự cộng lại: nhân viên kiểm hàng rồi điều chỉnh.</li>
 * </ul>
 */
@Component
public class OrderEffects {

    private final VoucherAppService vouchers;
    private final PaymentLedger ledger;
    private final EventPublisher publisher;

    public OrderEffects(VoucherAppService vouchers, PaymentLedger ledger, EventPublisher publisher) {
        this.vouchers = vouchers;
        this.ledger = ledger;
        this.publisher = publisher;
    }

    /** {@code saved}: đơn vừa lưu (đã có id) mà {@code events} thuộc về. */
    public Mono<Void> handle(Order saved, List<OrderEvent> events) {
        return Flux.fromIterable(events)
                .concatMap(event -> apply(saved, event))
                .then(publisher.publish(events));
    }

    private Mono<Void> apply(Order order, OrderEvent event) {
        return switch (event) {
            case OrderPlaced placed -> placed.voucherCode() == null
                    ? Mono.empty()
                    : vouchers.recordUsage(placed.voucherCode(), order.id(), placed.userId(), placed.discount());
            case OrderStatusChanged changed -> statusChanged(order, changed);
            case CancellationReasserted ignored -> Mono.empty();
        };
    }

    private Mono<Void> statusChanged(Order order, OrderStatusChanged e) {
        return switch (e.to()) {
            case CANCELLED -> vouchers.releaseUsage(order.id())
                    .then(ledger.expirePending(order))
                    .then(e.paid() ? ledger.requestRefund(order, "Hủy đơn: " + e.reason(), e.actor()) : Mono.<Void>empty());
            // actor null = cổng thanh toán (đã có Payment riêng); có actor = nhân viên xác nhận tay
            case PAID -> e.actor() != null ? ledger.recordManual(order) : Mono.empty();
            case COMPLETED -> e.paymentMethod() == PaymentMethod.COD ? ledger.recordCod(order) : Mono.empty();
            case RETURNED -> e.paid() ? ledger.requestRefund(order, "Trả hàng: " + e.reason(), e.actor()) : Mono.empty();
            default -> Mono.empty();
        };
    }
}
