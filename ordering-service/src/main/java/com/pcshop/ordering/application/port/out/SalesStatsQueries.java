package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.application.view.TopProduct;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Số liệu bán hàng cho dashboard admin, tính bằng SQL gom nhóm trên orders / order_items. */
public interface SalesStatsQueries {

    /** Số đơn và tổng tiền theo mã trạng thái, đơn tạo trong [from, to). */
    record StatusTotal(int status, long count, BigDecimal amount) {
    }

    Mono<List<StatusTotal>> totalsByStatus(LocalDateTime from, LocalDateTime to);

    /** Bán chạy theo số lượng, không tính đơn đã hủy / trả hàng. */
    Mono<List<TopProduct>> topProducts(LocalDateTime from, LocalDateTime to, int limit);
}
