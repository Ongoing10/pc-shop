package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Mono;

interface RefundRowRepository extends R2dbcRepository<RefundRow, Long> {

    Mono<Boolean> existsByPaymentId(Long paymentId);
}
