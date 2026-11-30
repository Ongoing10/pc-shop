package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.voucher.Voucher;
import com.pcshop.ordering.domain.voucher.VoucherUsage;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.UUID;

/** Lưu / nạp aggregate Voucher và các lượt dùng của nó. */
public interface VoucherRepository {

    Mono<Voucher> findByCode(String code);

    Mono<Voucher> findById(Long id);

    Flux<Voucher> findAllById(Collection<Long> ids);

    /** Mọi voucher, mới nhất trước. */
    Flux<Voucher> findAll();

    Flux<Voucher> findActive();

    Mono<Boolean> existsByCode(String code);

    /** Version cũ hơn DB thì lỗi OptimisticLockingFailureException → 409. */
    Mono<Voucher> save(Voucher voucher);

    Mono<Long> countUsages(Long voucherId, UUID userId);

    Mono<Void> saveUsage(VoucherUsage usage);

    Mono<VoucherUsage> findUsageByOrder(Long orderId);

    Mono<Void> deleteUsage(VoucherUsage usage);
}
