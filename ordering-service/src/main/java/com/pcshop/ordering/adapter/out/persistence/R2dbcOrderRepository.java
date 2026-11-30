package com.pcshop.ordering.adapter.out.persistence;

import com.pcshop.contracts.BusinessException;
import com.pcshop.ordering.application.port.out.OrderRepository;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.OrderLine;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Aggregate Order trên 3 bảng orders / order_items / order_status_histories. R2DBC không có quan hệ giữa bảng nên
 * adapter tự nạp dòng đơn kèm đơn, và tự ghi lịch sử trạng thái mới cùng lúc lưu.
 */
@Repository
class R2dbcOrderRepository implements OrderRepository {

    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final OrderRowRepository rows;
    private final OrderItemRowRepository items;
    private final OrderStatusHistoryRowRepository histories;
    private final DatabaseClient db;

    R2dbcOrderRepository(OrderRowRepository rows, OrderItemRowRepository items,
                         OrderStatusHistoryRowRepository histories, DatabaseClient db) {
        this.rows = rows;
        this.items = items;
        this.histories = histories;
        this.db = db;
    }

    @Override
    public Mono<Order> findByCode(String code) {
        return rows.findByCode(code).flatMap(this::withLines);
    }

    @Override
    public Mono<Order> findById(Long id) {
        return rows.findById(id).flatMap(this::withLines);
    }

    @Override
    public Flux<Order> findAllByCode(Collection<String> codes) {
        return rows.findAllByCodeIn(codes).concatMap(this::withLines);
    }

    @Override
    public Mono<Order> findByUserAndRequestId(UUID userId, String requestId) {
        return rows.findByUserIdAndRequestId(userId, requestId).flatMap(this::withLines);
    }

    @Override
    public Mono<Order> save(Order order) {
        if (order.id() == null) {
            return rows.save(OrderMapper.newRow(order)).flatMap(saved -> Flux.fromIterable(order.lines())
                    .concatMap(line -> items.save(OrderMapper.newItemRow(saved.getId(), line)))
                    .map(OrderMapper::toDomain)
                    .collectList()
                    .flatMap(lines -> saveHistory(saved.getId(), order).thenReturn(OrderMapper.toDomain(saved, lines))));
        }
        // nạp lại dòng để giữ cột audit created_*; version của aggregate quyết định optimistic lock
        return rows.findById(order.id())
                .switchIfEmpty(Mono.error(() -> BusinessException.notFound("đơn hàng", order.code())))
                .flatMap(row -> {
                    OrderMapper.copyMutable(order, row);
                    row.setVersion(order.version());
                    return rows.save(row);
                })
                .flatMap(saved -> saveHistory(saved.getId(), order).thenReturn(OrderMapper.toDomain(saved, order.lines())));
    }

    private Mono<Void> saveHistory(Long orderId, Order order) {
        return Flux.fromIterable(order.newStatusChanges())
                .concatMap(change -> histories.save(OrderMapper.historyRow(orderId, change)))
                .then();
    }

    @Override
    public Mono<String> nextCode(LocalDate date) {
        return db.sql("SELECT nextval('order_code_seq')")
                .map(row -> row.get(0, Long.class))
                .one()
                .map(n -> "DH" + date.format(CODE_DATE) + String.format("%06d", n));
    }

    private Mono<Order> withLines(OrderRow row) {
        return items.findAllByOrderIdOrderByIdAsc(row.getId())
                .map(OrderMapper::toDomain)
                .collectList()
                .map((List<OrderLine> lines) -> OrderMapper.toDomain(row, lines));
    }
}
