package com.pcshop.ordering.adapter.out.persistence;

import com.pcshop.ordering.application.port.out.SalesStatsQueries;
import com.pcshop.ordering.application.view.TopProduct;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Thống kê bán hàng bằng SQL gom nhóm. */
@Repository
class R2dbcSalesStatsQueries implements SalesStatsQueries {

    private final DatabaseClient db;

    R2dbcSalesStatsQueries(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<List<StatusTotal>> totalsByStatus(LocalDateTime from, LocalDateTime to) {
        return db.sql("""
                        SELECT status, COUNT(*) AS cnt, COALESCE(SUM(total_amount), 0) AS amount
                        FROM orders
                        WHERE created_at >= :from AND created_at < :to
                        GROUP BY status
                        ORDER BY status
                        """)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> new StatusTotal(row.get("status", Integer.class), row.get("cnt", Long.class),
                        row.get("amount", BigDecimal.class)))
                .all()
                .collectList();
    }

    @Override
    public Mono<List<TopProduct>> topProducts(LocalDateTime from, LocalDateTime to, int limit) {
        return db.sql("""
                        SELECT i.sku, MAX(i.product_name) AS product_name,
                               SUM(i.quantity) AS qty, SUM(i.line_total) AS revenue
                        FROM order_items i
                        JOIN orders o ON o.id = i.order_id
                        WHERE o.created_at >= :from AND o.created_at < :to AND o.status NOT IN (7, 8) -- CANCELLED, RETURNED
                        GROUP BY i.sku
                        ORDER BY qty DESC, revenue DESC
                        LIMIT :limit
                        """)
                .bind("from", from)
                .bind("to", to)
                .bind("limit", limit)
                .map((row, meta) -> new TopProduct(row.get("sku", String.class), row.get("product_name", String.class),
                        row.get("qty", Long.class), row.get("revenue", BigDecimal.class)))
                .all()
                .collectList();
    }
}
