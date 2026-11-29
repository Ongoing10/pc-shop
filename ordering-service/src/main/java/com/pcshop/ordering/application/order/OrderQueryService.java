package com.pcshop.ordering.application.order;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.PageResponse;
import com.pcshop.ordering.application.port.out.OrderQueries;
import com.pcshop.ordering.application.view.OrderDetail;
import com.pcshop.ordering.application.view.OrderFilter;
import com.pcshop.ordering.application.view.OrderItemView;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.application.view.StatusHistoryView;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.UUID;

/**
 * Use case đọc đơn hàng (read model, không qua aggregate). Kiểm tra QUYỀN SỞ HỮU ở đây:
 * khách chỉ xem đơn của mình, nhân viên xem mọi đơn.
 */
@Service
public class OrderQueryService {

    private final OrderQueries queries;

    public OrderQueryService(OrderQueries queries) {
        this.queries = queries;
    }

    public Mono<OrderView> findVisible(String code, AuthUser user) {
        return queries.findByCode(code)
                .switchIfEmpty(Mono.error(() -> BusinessException.notFound("đơn hàng", code)))
                .flatMap(order -> order.userId().equals(user.id()) || user.isStaff()
                        ? Mono.just(order)
                        : Mono.<OrderView>error(BusinessException.forbidden("Đây không phải đơn của bạn")));
    }

    public Mono<OrderDetail> detail(String code, AuthUser user) {
        return findVisible(code, user)
                .flatMap(order -> queries.items(order.id()).map(items -> new OrderDetail(order, items)));
    }

    public Flux<StatusHistoryView> timeline(String code, AuthUser user) {
        return findVisible(code, user).flatMapMany(order -> queries.history(order.id()));
    }

    /** Đơn của một khách, mới nhất trước (lọc theo status nếu có). */
    public Mono<PageResponse<OrderView>> findByUser(UUID userId, Integer status, int page, int size) {
        return queries.findByUser(userId, status, page, size);
    }

    /** Mã đơn HOÀN TẤT gần nhất của user có chứa SKU (review-service đánh dấu "đã mua hàng"). */
    public Mono<String> lastCompletedOrderWithSku(UUID userId, String sku) {
        return queries.lastCompletedOrderWithSku(userId, sku);
    }

    public Mono<PageResponse<OrderView>> search(OrderFilter filter, int page, int size) {
        return queries.search(filter, page, size);
    }

    public Mono<Long> countForAdmin(OrderFilter filter) {
        return queries.count(filter);
    }

    public Flux<OrderView> listForAdmin(OrderFilter filter, int limit) {
        return queries.list(filter, limit);
    }

    public Flux<OrderItemView> itemsOf(Collection<Long> orderIds) {
        return queries.itemsOf(orderIds);
    }
}
