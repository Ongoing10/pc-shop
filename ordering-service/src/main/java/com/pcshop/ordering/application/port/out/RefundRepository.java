package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.payment.Refund;
import reactor.core.publisher.Mono;

/** Lưu / nạp aggregate Refund. */
public interface RefundRepository {

    Mono<Refund> findById(Long id);

    Mono<Boolean> existsForPayment(Long paymentId);

    Mono<Refund> save(Refund refund);
}
