package com.pcshop.ordering.application.payment;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BusinessException;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.order.OrderCommandService;
import com.pcshop.ordering.application.order.OrderQueryService;
import com.pcshop.ordering.application.port.out.OrderRepository;
import com.pcshop.ordering.application.port.out.PaymentGatewayPort;
import com.pcshop.ordering.application.port.out.PaymentQueries;
import com.pcshop.ordering.application.port.out.PaymentRepository;
import com.pcshop.ordering.application.view.PaymentView;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.payment.Payment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Thanh toán online cho đơn AWAITING_PAYMENT.
 * <ol>
 *   <li>{@link #start}: tạo Payment PENDING, trả URL cổng thanh toán (VNPay, hoặc trang giả lập).</li>
 *   <li>Cổng báo kết quả (IPN / return URL / trang giả lập) → {@link #complete}: SUCCESS → đơn PAID; FAILED → khách thử
 *       lại được đến khi hết hạn. Tiền về khi đơn đã bị hủy (quá hạn) → tạo yêu cầu hoàn tiền.</li>
 * </ol>
 */
@Service
public class PaymentAppService {

    /** Kết quả POST /payments/{orderCode}. */
    public record PaymentInit(String paymentCode, String paymentUrl, BigDecimal amount, LocalDateTime expiresAt,
                              String gateway) {
    }

    /** Kết quả xử lý thông báo của cổng thanh toán. */
    public enum Outcome { PAID, FAILED, REFUND_PENDING, ALREADY_PROCESSED, NOT_FOUND, AMOUNT_MISMATCH }

    public record CompleteResult(Outcome outcome, String orderCode) {
    }

    private static final Logger log = LoggerFactory.getLogger(PaymentAppService.class);

    private final PaymentRepository payments;
    private final PaymentQueries paymentQueries;
    private final OrderRepository orders;
    private final OrderCommandService orderCommands;
    private final OrderQueryService orderQueries;
    private final PaymentLedger ledger;
    private final PaymentGatewayPort gateway;
    private final Duration timeout;

    public PaymentAppService(PaymentRepository payments, PaymentQueries paymentQueries, OrderRepository orders,
                             OrderCommandService orderCommands, OrderQueryService orderQueries, PaymentLedger ledger,
                             PaymentGatewayPort gateway,
                             @Value("${pcshop.order.payment-timeout:PT15M}") Duration timeout) {
        this.payments = payments;
        this.paymentQueries = paymentQueries;
        this.orders = orders;
        this.orderCommands = orderCommands;
        this.orderQueries = orderQueries;
        this.ledger = ledger;
        this.gateway = gateway;
        this.timeout = timeout;
    }

    /** Chủ đơn bắt đầu (hoặc thử lại) thanh toán. Mỗi lần một payment_code mới: &lt;mã đơn&gt;-&lt;lần&gt;. */
    @Transactional
    public Mono<PaymentInit> start(String orderCode, AuthUser user, String clientIp) {
        return findOrder(orderCode).flatMap(order -> {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime expiresAt = order.checkPayableBy(user.id(), now, timeout);
            return payments.countByOrder(order.id())
                    .flatMap(count -> payments.save(Payment.start(order, count + 1, expiresAt, now)))
                    .map(p -> {
                        PaymentGatewayPort.Redirect redirect = gateway.redirectFor(order, p, clientIp);
                        return new PaymentInit(p.paymentCode(), redirect.paymentUrl(), p.amount().amount(),
                                p.expiredAt(), redirect.gateway());
                    });
        });
    }

    /** Các lần thanh toán của đơn (chủ đơn hoặc nhân viên), mới nhất trước. */
    public Flux<PaymentView> listForOrder(String orderCode, AuthUser user) {
        return orderQueries.findVisible(orderCode, user).flatMapMany(order -> paymentQueries.byOrder(order.id()));
    }

    /**
     * Ghi kết quả một lần thanh toán. Gọi lại nhiều lần (IPN + return URL, cổng gửi lại) chỉ xử lý lần đầu.
     *
     * @param amount số tiền cổng báo đã thu (null = không kiểm tra, dùng cho trang giả lập)
     */
    @Transactional
    public Mono<CompleteResult> complete(String paymentCode, boolean success, BigDecimal amount,
                                         String providerTransactionId, String bankCode, Map<String, String> raw) {
        return payments.findByCode(paymentCode)
                .flatMap(p -> orders.findById(p.orderId()).flatMap(order -> {
                    Payment.ResultOutcome outcome = p.recordGatewayResult(success, Money.ofNullable(amount),
                            providerTransactionId, bankCode, raw, LocalDateTime.now());
                    return switch (outcome) {
                        case ALREADY_PROCESSED -> Mono.just(new CompleteResult(Outcome.ALREADY_PROCESSED, order.code()));
                        case AMOUNT_MISMATCH -> Mono.just(new CompleteResult(Outcome.AMOUNT_MISMATCH, order.code()));
                        case RECORDED -> payments.saveGatewayResult(p).flatMap(claimed -> claimed
                                ? afterResult(p, order, success, paymentCode)
                                // bên kia (IPN / return URL) vừa ghi xong
                                : Mono.just(new CompleteResult(Outcome.ALREADY_PROCESSED, order.code())));
                    };
                }))
                .defaultIfEmpty(new CompleteResult(Outcome.NOT_FOUND, null));
    }

    private Mono<CompleteResult> afterResult(Payment p, Order order, boolean success, String paymentCode) {
        if (!success) {
            return Mono.just(new CompleteResult(Outcome.FAILED, order.code()));
        }
        if (order.isAwaitingPayment()) {
            return orderCommands.markPaid(order, "Thanh toán thành công (" + paymentCode + ")")
                    .thenReturn(new CompleteResult(Outcome.PAID, order.code()));
        }
        // Tiền về khi đơn đã hủy (quá hạn / khách hủy) hoặc đơn đã được thanh toán bằng lần khác: hoàn tiền
        log.warn("Thanh toán {} thành công nhưng đơn {} ở trạng thái {}{}, tạo yêu cầu hoàn tiền",
                paymentCode, order.code(), order.status(),
                p.wasExpiredBeforeResult() ? " (lần thanh toán đã hết hạn)" : "");
        return ledger.requestRefund(p, "Tiền về khi đơn không còn chờ thanh toán", null)
                .thenReturn(new CompleteResult(Outcome.REFUND_PENDING, order.code()));
    }

    private Mono<Order> findOrder(String code) {
        return orders.findByCode(code).switchIfEmpty(Mono.error(() -> BusinessException.notFound("đơn hàng", code)));
    }
}
