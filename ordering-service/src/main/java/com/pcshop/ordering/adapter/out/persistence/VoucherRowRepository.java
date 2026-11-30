package com.pcshop.ordering.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

interface VoucherRowRepository extends R2dbcRepository<VoucherRow, Long> {

    Flux<VoucherRow> findAllByIsActiveOrderByIdDesc(Integer isActive);

    Flux<VoucherRow> findAllByOrderByIdDesc();

    Mono<Boolean> existsByCode(String code);

    Mono<VoucherRow> findByCode(String code);
}
