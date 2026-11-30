package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;

import java.util.Collection;

interface OrderItemRowRepository extends R2dbcRepository<OrderItemRow, Long> {

    Flux<OrderItemRow> findAllByOrderIdOrderByIdAsc(Long orderId);

    Flux<OrderItemRow> findAllByOrderIdInOrderByOrderIdAscIdAsc(Collection<Long> orderIds);
}
