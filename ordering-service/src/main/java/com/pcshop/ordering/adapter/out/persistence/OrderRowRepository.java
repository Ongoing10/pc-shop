package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.UUID;

interface OrderRowRepository extends R2dbcRepository<OrderRow, Long> {

    Mono<OrderRow> findByCode(String code);

    Flux<OrderRow> findAllByCodeIn(Collection<String> codes);

    Mono<OrderRow> findByUserIdAndRequestId(UUID userId, String requestId);
}
