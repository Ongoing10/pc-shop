package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.order.Order;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

/** Lưu / nạp aggregate Order (kèm dòng đơn); lịch sử trạng thái mới được ghi cùng lúc lưu. */
public interface OrderRepository {

    Mono<Order> findByCode(String code);

    Mono<Order> findById(Long id);

    Flux<Order> findAllByCode(Collection<String> codes);

    /** Đơn đã tạo bằng cùng Idempotency-Key của user. */
    Mono<Order> findByUserAndRequestId(UUID userId, String requestId);

    /**
     * Ghi đơn (mới: kèm các dòng) và các lần đổi trạng thái chưa lưu. Trả đơn đã lưu (có id, version mới).
     * Version cũ hơn DB (người khác vừa sửa) thì lỗi OptimisticLockingFailureException → 409.
     */
    Mono<Order> save(Order order);

    /** Mã đơn mới: DH + ngày + 6 số từ sequence (không trùng kể cả khi đặt cùng lúc). */
    Mono<String> nextCode(LocalDate date);
}
