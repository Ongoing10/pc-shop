package com.pcshop.ordering.application.order;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.checkout.CheckoutService;
import com.pcshop.ordering.application.port.out.AddressBookPort;
import com.pcshop.ordering.application.port.out.CartPort;
import com.pcshop.ordering.application.port.out.OrderQueries;
import com.pcshop.ordering.application.port.out.OrderRepository;
import com.pcshop.ordering.application.view.OrderDetail;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.OrderLine;
import com.pcshop.ordering.domain.order.OrderPricing;
import com.pcshop.ordering.domain.order.OrderStatus;
import com.pcshop.ordering.domain.order.PaymentMethod;
import com.pcshop.ordering.domain.order.ShippingInfo;
import com.pcshop.ordering.domain.order.event.OrderEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Use case ghi của đơn hàng: tạo đơn, hủy, đổi trạng thái, xác nhận thanh toán, hủy quá hạn.
 * Mỗi use case: nạp aggregate → gọi hành vi của {@link Order} (quy tắc nằm ở đó) → lưu → xử lý domain event
 * ({@link OrderEffects}), tất cả trong MỘT transaction. Kết quả trả về đọc lại từ read model.
 */
@Service
public class OrderCommandService {

    private final OrderRepository orders;
    private final OrderQueries queries;
    private final OrderEffects effects;

    public OrderCommandService(OrderRepository orders, OrderQueries queries, OrderEffects effects) {
        this.orders = orders;
        this.queries = queries;
        this.effects = effects;
    }

    /**
     * Ghi đơn PENDING từ kết quả tính tiền: đơn + dòng đơn + lịch sử + lượt dùng voucher + event order.created,
     * tất cả trong MỘT transaction. Inventory nhận event để giữ hàng.
     */
    @Transactional
    public Mono<OrderDetail> place(AuthUser user, CheckoutService.Quote quote, PaymentMethod paymentMethod, String note,
                                   String requestId) {
        boolean voucherApplied = quote.voucher() != null && quote.voucher().valid();
        AddressBookPort.Address address = quote.address();
        LocalDateTime now = LocalDateTime.now();
        List<OrderLine> lines = quote.items().stream().map(line -> toLine(line, now)).toList();
        OrderPricing pricing = OrderPricing.of(Money.of(quote.subtotal()), Money.of(quote.discountAmount()),
                Money.of(quote.shippingFee()));
        return orders.nextCode(LocalDate.now())
                .map(code -> Order.place(code, user.id(), user.email(),
                        new ShippingInfo(address.receiverName(), address.receiverPhone(), address.fullAddress()),
                        paymentMethod, lines, pricing, voucherApplied ? quote.voucher().code() : null, note, requestId,
                        now))
                .flatMap(this::persist)
                .flatMap(saved -> detail(saved.id()));
    }

    private static OrderLine toLine(CartPort.CartLine line, LocalDateTime now) {
        return OrderLine.snapshot(line.productId(), line.sku(), line.name(), line.imageUrl(), line.categoryCode(),
                Money.of(line.unitPrice()), line.quantity(), Money.of(line.lineTotal()), line.warrantyMonths(), now);
    }

    /** Đơn đã tạo bằng cùng Idempotency-Key của user (đặt trùng do bấm đúp / gửi lại request). */
    public Mono<OrderDetail> findByRequestId(UUID userId, String requestId) {
        return orders.findByUserAndRequestId(userId, requestId).flatMap(order -> detail(order.id()));
    }

    /** Khách tự hủy đơn của mình (quy tắc: {@link Order#cancelByCustomer}). */
    @Transactional
    public Mono<OrderView> cancelByOwner(String code, AuthUser user, String reason) {
        return change(code, order -> order.cancelByCustomer(user.id(), reason, LocalDateTime.now()));
    }

    /** Nhân viên đổi trạng thái (permission order:update-status, kiểm tra ở controller). */
    @Transactional
    public Mono<OrderView> changeStatus(String code, int toStatus, String reason, AuthUser user) {
        OrderStatus to = OrderStatus.of(toStatus);
        return change(code, order -> order.changeStatusByStaff(to, reason, user.id(), LocalDateTime.now()));
    }

    /**
     * Đổi trạng thái nhiều đơn cùng lúc, "tất cả hoặc không": một đơn không tồn tại hoặc không chuyển được thì
     * không đổi đơn nào.
     */
    @Transactional
    public Mono<List<OrderView>> changeStatusAll(List<String> codes, int toStatus, String reason, AuthUser user) {
        BulkErrors errors = BulkErrors.check(codes);
        OrderStatus to = OrderStatus.of(toStatus);
        return orders.findAllByCode(codes).collectList().flatMap(found -> {
            codes.stream().filter(code -> found.stream().noneMatch(o -> o.code().equals(code)))
                    .forEach(code -> errors.add(code, "Không tìm thấy đơn hàng"));
            found.forEach(order -> errors.tryRun(order.code(), () -> order.checkStaffTransition(to, reason)));
            errors.throwIfAny();
            found.sort(Comparator.comparing(o -> codes.indexOf(o.code())));
            LocalDateTime now = LocalDateTime.now();
            return Flux.fromIterable(found)
                    .concatMap(order -> {
                        order.changeStatusByStaff(to, reason, user.id(), now);
                        return persist(order);
                    })
                    .concatMap(saved -> queries.findById(saved.id()))
                    .collectList();
        });
    }

    /** Cổng thanh toán báo thành công (PaymentAppService, trong transaction của nó): AWAITING_PAYMENT → PAID. */
    public Mono<Order> markPaid(Order order, String reason) {
        order.markPaid(reason, LocalDateTime.now());
        return persist(order);
    }

    /** Hệ thống hủy đơn chưa thanh toán quá hạn; đơn đã đổi trạng thái trong lúc đó thì bỏ qua (rỗng). */
    @Transactional
    public Mono<Order> expireUnpaid(String code) {
        return orders.findByCode(code)
                .filter(order -> order.expireUnpaid(LocalDateTime.now()))
                .flatMap(this::persist);
    }

    /** Lưu đơn rồi xử lý các domain event nó vừa ghi; phải chạy trong transaction của use case. */
    Mono<Order> persist(Order order) {
        List<OrderEvent> events = order.pullEvents();
        return orders.save(order).flatMap(saved -> effects.handle(saved, events).thenReturn(saved));
    }

    Mono<Order> load(String code) {
        return orders.findByCode(code).switchIfEmpty(Mono.error(() -> BusinessException.notFound("đơn hàng", code)));
    }

    private Mono<OrderView> change(String code, Consumer<Order> behavior) {
        return load(code)
                .flatMap(order -> {
                    behavior.accept(order);
                    return persist(order);
                })
                .flatMap(saved -> queries.findById(saved.id()));
    }

    private Mono<OrderDetail> detail(Long orderId) {
        return queries.findById(orderId)
                .flatMap(view -> queries.items(orderId).map(items -> new OrderDetail(view, items)));
    }
}
