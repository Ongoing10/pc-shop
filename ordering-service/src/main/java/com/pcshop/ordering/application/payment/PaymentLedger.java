package com.pcshop.ordering.application.payment;

import com.pcshop.ordering.application.port.out.PaymentRepository;
import com.pcshop.ordering.application.port.out.RefundRepository;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.payment.Payment;
import com.pcshop.ordering.domain.payment.Refund;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Sổ tiền của đơn khi đơn đổi trạng thái (gọi từ OrderEffects, trong transaction của lần đổi):
 * COD hoàn tất / nhân viên xác nhận tay → một Payment SUCCESS; hủy → các lần thanh toán đang chờ hết hạn;
 * hủy/trả đơn đã thu tiền → yêu cầu hoàn tiền.
 */
@Component
public class PaymentLedger {

    private static final Logger log = LoggerFactory.getLogger(PaymentLedger.class);

    private final PaymentRepository payments;
    private final RefundRepository refunds;

    public PaymentLedger(PaymentRepository payments, RefundRepository refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    /** COD giao xong: tiền mặt đã thu (để trả hàng thì có cái mà hoàn). */
    public Mono<Void> recordCod(Order order) {
        return payments.save(Payment.cashOnDelivery(order, LocalDateTime.now())).then();
    }

    /** Nhân viên xác nhận tay "đã thanh toán". Cổng thanh toán báo về thì đã có Payment riêng, không đi qua đây. */
    public Mono<Void> recordManual(Order order) {
        return payments.save(Payment.confirmedManually(order, LocalDateTime.now())).then();
    }

    public Mono<Void> expirePending(Order order) {
        return payments.expirePending(order.id());
    }

    /**
     * Yêu cầu hoàn tiền cho lần thanh toán thành công gần nhất của đơn. Đơn đã thu tiền nhưng không có Payment
     * (dữ liệu mẫu cũ) thì chỉ ghi log để nhân viên tự xử lý.
     */
    public Mono<Void> requestRefund(Order order, String reason, UUID actor) {
        return payments.latestSucceeded(order.id())
                .switchIfEmpty(Mono.fromRunnable(() ->
                        log.warn("Đơn {} đã thu tiền nhưng không có dòng payments, không tạo được yêu cầu hoàn tiền", order.code())))
                .flatMap(payment -> requestRefund(payment, reason, actor));
    }

    /** Mỗi lần thanh toán tối đa một yêu cầu hoàn tiền. */
    public Mono<Void> requestRefund(Payment payment, String reason, UUID actor) {
        return refunds.existsForPayment(payment.id()).flatMap(exists -> exists
                ? Mono.<Void>empty()
                : refunds.save(Refund.requestFor(payment, reason, actor, LocalDateTime.now())).then());
    }
}
