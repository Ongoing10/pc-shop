package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;

interface OrderStatusHistoryRowRepository extends R2dbcRepository<OrderStatusHistoryRow, Long> {

    Flux<OrderStatusHistoryRow> findAllByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);
}
