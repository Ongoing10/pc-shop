package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.payment.Payment;
import reactor.core.publisher.Mono;

/** Lưu / nạp aggregate Payment. */
public interface PaymentRepository {

    Mono<Payment> findByCode(String paymentCode);

    Mono<Payment> findById(Long id);

    Mono<Long> countByOrder(Long orderId);

    /** Lần thanh toán thành công gần nhất của đơn. */
    Mono<Payment> latestSucceeded(Long orderId);

    Mono<Payment> save(Payment payment);

    /**
     * Ghi kết quả cổng thanh toán CHỈ KHI lần thanh toán trong DB vẫn còn PENDING/EXPIRED. IPN và return URL có thể
     * đến cùng lúc: chỉ một bên được true, bên kia false (đã xử lý).
     */
    Mono<Boolean> saveGatewayResult(Payment payment);

    /** Đơn hủy: các lần thanh toán còn chờ chuyển EXPIRED (cổng báo thành công sau đó → hoàn tiền). */
    Mono<Void> expirePending(Long orderId);
}
