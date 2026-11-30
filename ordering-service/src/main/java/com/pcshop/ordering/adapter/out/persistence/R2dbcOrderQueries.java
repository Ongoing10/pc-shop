package com.pcshop.ordering.adapter.out.persistence;

import com.pcshop.contracts.PageResponse;
import com.pcshop.ordering.application.port.out.OrderQueries;
import com.pcshop.ordering.application.view.OrderFilter;
import com.pcshop.ordering.application.view.OrderItemView;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.application.view.StatusHistoryView;
import com.pcshop.ordering.domain.order.OrderStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Read model đơn hàng: đọc thẳng các bảng ra view, không dựng aggregate. */
@Repository
class R2dbcOrderQueries implements OrderQueries {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final OrderRowRepository rows;
    private final OrderItemRowRepository items;
    private final OrderStatusHistoryRowRepository histories;
    private final R2dbcEntityTemplate template;
    private final DatabaseClient db;

    R2dbcOrderQueries(OrderRowRepository rows, OrderItemRowRepository items, OrderStatusHistoryRowRepository histories,
                      R2dbcEntityTemplate template, DatabaseClient db) {
        this.rows = rows;
        this.items = items;
        this.histories = histories;
        this.template = template;
        this.db = db;
    }

    @Override
    public Mono<OrderView> findByCode(String code) {
        return rows.findByCode(code).map(OrderMapper::toView);
    }

    @Override
    public Mono<OrderView> findById(Long id) {
        return rows.findById(id).map(OrderMapper::toView);
    }

    @Override
    public Mono<List<OrderItemView>> items(Long orderId) {
        return items.findAllByOrderIdOrderByIdAsc(orderId).map(OrderMapper::toView).collectList();
    }

    @Override
    public Flux<OrderItemView> itemsOf(Collection<Long> orderIds) {
        return items.findAllByOrderIdInOrderByOrderIdAscIdAsc(orderIds).map(OrderMapper::toView);
    }

    @Override
    public Flux<StatusHistoryView> history(Long orderId) {
        return histories.findAllByOrderIdOrderByCreatedAtAscIdAsc(orderId).map(OrderMapper::toView);
    }

    @Override
    public Mono<PageResponse<OrderView>> search(OrderFilter filter, int page, int size) {
        return page(adminCriteria(filter), page, size);
    }

    @Override
    public Mono<PageResponse<OrderView>> findByUser(UUID userId, Integer status, int page, int size) {
        Criteria criteria = Criteria.where("userId").is(userId);
        if (status != null) {
            criteria = criteria.and("status").is(status);
        }
        return page(criteria, page, size);
    }

    @Override
    public Mono<Long> count(OrderFilter filter) {
        return template.count(Query.query(adminCriteria(filter)), OrderRow.class);
    }

    @Override
    public Flux<OrderView> list(OrderFilter filter, int limit) {
        return template.select(OrderRow.class)
                .matching(Query.query(adminCriteria(filter)).sort(NEWEST_FIRST).limit(limit))
                .all()
                .map(OrderMapper::toView);
    }

    @Override
    public Mono<String> lastCompletedOrderWithSku(UUID userId, String sku) {
        return db.sql("""
                        SELECT o.code FROM orders o JOIN order_items i ON i.order_id = o.id
                        WHERE o.user_id = :userId AND i.sku = :sku AND o.status = :status
                        ORDER BY o.completed_at DESC NULLS LAST, o.id DESC LIMIT 1""")
                .bind("userId", userId)
                .bind("sku", sku)
                .bind("status", OrderStatus.COMPLETED.code())
                .map(row -> row.get("code", String.class))
                .one();
    }

    @Override
    public Flux<String> awaitingPaymentPlacedBefore(LocalDateTime placedBefore) {
        return template.select(OrderRow.class)
                .matching(Query.query(Criteria.where("status").is(OrderStatus.AWAITING_PAYMENT.code())
                        .and("placedAt").lessThan(placedBefore)))
                .all()
                .map(OrderRow::getCode);
    }

    private Mono<PageResponse<OrderView>> page(Criteria criteria, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        Query query = Query.query(criteria);
        Mono<List<OrderView>> content = template.select(OrderRow.class)
                .matching(query.sort(NEWEST_FIRST).limit(safeSize).offset((long) safePage * safeSize))
                .all()
                .map(OrderMapper::toView)
                .collectList();
        Mono<Long> total = template.count(query, OrderRow.class);
        return Mono.zip(content, total).map(t -> PageResponse.of(t.getT1(), safePage, safeSize, t.getT2()));
    }

    private static Criteria adminCriteria(OrderFilter f) {
        Criteria criteria = Criteria.empty();
        if (f.status() != null) {
            criteria = criteria.and("status").is(f.status());
        }
        if (f.from() != null) {
            criteria = criteria.and("createdAt").greaterThanOrEquals(f.from().atStartOfDay());
        }
        if (f.to() != null) {
            criteria = criteria.and("createdAt").lessThan(f.to().plusDays(1).atStartOfDay());
        }
        if (f.q() != null && !f.q().isBlank()) {
            String pattern = "%" + f.q().trim().replace("%", "\\%").replace("_", "\\_") + "%";
            criteria = criteria.and(Criteria.where("code").like(pattern).ignoreCase(true)
                    .or("receiverPhone").like(pattern)
                    .or(Criteria.where("receiverName").like(pattern).ignoreCase(true)));
        }
        return criteria;
    }
}
