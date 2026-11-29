package com.pcshop.ordering.adapter.in.web;

import com.pcshop.common.webflux.security.CurrentUser;
import com.pcshop.contracts.PageResponse;
import com.pcshop.contracts.ResponseData;
import com.pcshop.ordering.application.order.OrderCommandService;
import com.pcshop.ordering.application.order.OrderQueryService;
import com.pcshop.ordering.application.order.PlaceOrderService;
import com.pcshop.ordering.application.view.OrderDetail;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.application.view.StatusHistoryView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

/**
 * Đơn hàng phía khách. Quản trị: AdminOrderController.
 * Thanh toán online: PaymentController.
 */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    /**
     * @param paymentMethod 1-COD, 2-VNPAY, 3-MOMO
     * @param expectedTotal tổng tiền client đang hiển thị (từ preview); khác số tính lại thì từ chối để khách xem lại
     */
    public record PlaceOrderRequest(@NotNull Long addressId, @Size(max = 50) String voucherCode,
                                    @NotNull @Min(1) @Max(3) Integer paymentMethod, @Size(max = 500) String note,
                                    @PositiveOrZero BigDecimal expectedTotal) {
    }

    public record CancelRequest(@NotBlank @Size(max = 255) String reason) {
    }

    public record PurchaseCheck(String sku, boolean purchased, String orderCode) {
    }

    private final OrderQueryService queries;
    private final OrderCommandService commands;
    private final PlaceOrderService placement;

    public OrderController(OrderQueryService queries, OrderCommandService commands, PlaceOrderService placement) {
        this.queries = queries;
        this.commands = commands;
        this.placement = placement;
    }

    /**
     * Đặt hàng từ giỏ hiện tại. Trả đơn PENDING (đang giữ hàng); vài giây sau Saga chuyển sang CONFIRMED (COD),
     * AWAITING_PAYMENT (online) hoặc CANCELLED (hết hàng). Giỏ được xóa sau khi đặt.
     */
    @PostMapping
    public Mono<ResponseData<OrderDetail>> place(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PlaceOrderRequest request) {
        PlaceOrderService.PlaceOrderCommand command = new PlaceOrderService.PlaceOrderCommand(request.addressId(),
                request.voucherCode(), request.paymentMethod(), request.note(), request.expectedTotal());
        return Mono.zip(CurrentUser.require(), CurrentUser.token())
                .flatMap(t -> placement.place(t.getT1(), t.getT2(), command, idempotencyKey))
                .map(ResponseData::success);
    }

    /** Đơn của chính người đang đăng nhập, mới nhất trước, phân trang; lọc theo status nếu có. */
    @GetMapping("/my")
    public Mono<ResponseData<PageResponse<OrderView>>> myOrders(@RequestParam(required = false) Integer status,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "10") int size) {
        return CurrentUser.require()
                .flatMap(user -> queries.findByUser(user.id(), status, page, size))
                .map(ResponseData::success);
    }

    /**
     * Người đang đăng nhập đã mua SKU này chưa (có đơn HOÀN TẤT chứa SKU). review-service gọi (chuyển tiếp token)
     * để đánh dấu "đã mua hàng"; frontend cũng dùng được để hiện nút "Viết đánh giá".
     */
    @GetMapping("/purchased")
    public Mono<ResponseData<PurchaseCheck>> purchased(@RequestParam String sku) {
        return CurrentUser.require()
                .flatMap(user -> queries.lastCompletedOrderWithSku(user.id(), sku)
                        .map(code -> new PurchaseCheck(sku, true, code))
                        .defaultIfEmpty(new PurchaseCheck(sku, false, null)))
                .map(ResponseData::success);
    }

    /** Khách chỉ xem đơn của mình, nhân viên xem mọi đơn (kiểm tra ở OrderQueryService). */
    @GetMapping("/{code}")
    public Mono<ResponseData<OrderDetail>> byCode(@PathVariable String code) {
        return CurrentUser.require().flatMap(user -> queries.detail(code, user)).map(ResponseData::success);
    }

    /** Lịch sử trạng thái của đơn (chủ đơn hoặc nhân viên). */
    @GetMapping("/{code}/timeline")
    public Mono<ResponseData<List<StatusHistoryView>>> timeline(@PathVariable String code) {
        return CurrentUser.require()
                .flatMapMany(user -> queries.timeline(code, user))
                .collectList()
                .map(ResponseData::success);
    }

    /** Khách tự hủy đơn khi PENDING/AWAITING_PAYMENT/CONFIRMED và chưa thanh toán. */
    @PostMapping("/{code}/cancel")
    public Mono<ResponseData<OrderView>> cancel(@PathVariable String code, @Valid @RequestBody CancelRequest request) {
        return CurrentUser.require()
                .flatMap(user -> commands.cancelByOwner(code, user, request.reason()))
                .map(ResponseData::success);
    }
}
