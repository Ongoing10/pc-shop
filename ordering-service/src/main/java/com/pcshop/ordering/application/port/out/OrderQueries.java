package com.pcshop.ordering.application.port.out;

import com.pcshop.contracts.PageResponse;
import com.pcshop.ordering.application.view.OrderFilter;
import com.pcshop.ordering.application.view.OrderItemView;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.application.view.StatusHistoryView;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Read model của đơn hàng (CQRS mức nhẹ): đọc thẳng bảng ra view cho API, không đi qua aggregate.
 * Kiểm tra quyền xem nằm ở application (OrderQueryService).
 */
public interface OrderQueries {

    Mono<OrderView> findByCode(String code);

    Mono<OrderView> findById(Long id);

    Mono<List<OrderItemView>> items(Long orderId);

    /** Dòng đơn của nhiều đơn, theo thứ tự đơn rồi thứ tự dòng (export). */
    Flux<OrderItemView> itemsOf(Collection<Long> orderIds);

    Flux<StatusHistoryView> history(Long orderId);

    Mono<PageResponse<OrderView>> search(OrderFilter filter, int page, int size);

    Mono<PageResponse<OrderView>> findByUser(UUID userId, Integer status, int page, int size);

    Mono<Long> count(OrderFilter filter);

    /** Đơn khớp bộ lọc, cùng thứ tự với {@link #search}, tối đa {@code limit} đơn. */
    Flux<OrderView> list(OrderFilter filter, int limit);

    /** Mã đơn HOÀN TẤT gần nhất của user có chứa SKU; rỗng nếu chưa mua. */
    Mono<String> lastCompletedOrderWithSku(UUID userId, String sku);

    /** Mã các đơn online chờ thanh toán đặt trước {@code placedBefore}. */
    Flux<String> awaitingPaymentPlacedBefore(LocalDateTime placedBefore);
}
