package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Mono;

import java.util.UUID;

interface VoucherUsageRowRepository extends R2dbcRepository<VoucherUsageRow, Long> {

    Mono<Long> countByVoucherIdAndUserId(Long voucherId, UUID userId);

    Mono<VoucherUsageRow> findByOrderId(Long orderId);
}
