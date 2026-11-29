package com.pcshop.ordering.application.payment;

import com.pcshop.contracts.BusinessException;
import com.pcshop.ordering.application.port.out.OrderRepository;
import com.pcshop.ordering.application.port.out.PaymentQueries;
import com.pcshop.ordering.application.port.out.PaymentRepository;
import com.pcshop.ordering.application.port.out.RefundRepository;
import com.pcshop.ordering.application.view.RefundSummary;
import com.pcshop.ordering.application.view.RefundView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * Yêu cầu hoàn tiền (tạo tự động khi hủy/trả đơn đã thu tiền). Chưa gọi API hoàn tiền của cổng: nhân viên hoàn trên
 * trang quản trị VNPay (hoặc trả tiền mặt với COD) rồi đánh dấu đã hoàn.
 */
@Service
public class RefundAppService {

    private final RefundRepository refunds;
    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final PaymentQueries queries;

    public RefundAppService(RefundRepository refunds, PaymentRepository payments, OrderRepository orders,
                            PaymentQueries queries) {
        this.refunds = refunds;
        this.payments = payments;
        this.orders = orders;
        this.queries = queries;
    }

    public Flux<RefundSummary> list(Integer status) {
        return queries.refunds(status);
    }

    /**
     * Đánh dấu đã hoàn tiền: Refund COMPLETED, Payment REFUNDED, đơn "đã hoàn tiền" nếu không còn lần thanh toán
     * thành công nào khác (tiền thừa của lần thanh toán khác thì đơn vẫn "đã thanh toán").
     */
    @Transactional
    public Mono<RefundView> complete(Long id, String providerRefundId) {
        LocalDateTime now = LocalDateTime.now();
        return refunds.findById(id)
                .switchIfEmpty(Mono.error(() -> BusinessException.notFound("yêu cầu hoàn tiền", id)))
                .flatMap(refund -> {
                    refund.complete(providerRefundId, now);
                    return refunds.save(refund);
                })
                .flatMap(saved -> payments.findById(saved.paymentId())
                        .flatMap(p -> {
                            p.markRefunded(now);
                            return payments.save(p);
                        })
                        .flatMap(p -> payments.latestSucceeded(p.orderId())
                                .hasElement()
                                .filter(stillPaid -> !stillPaid)
                                .flatMap(x -> orders.findById(p.orderId())))
                        .flatMap(order -> {
                            order.markRefunded();
                            return orders.save(order);
                        })
                        .thenReturn(RefundView.of(saved)));
    }
}
