package com.pcshop.ordering.application.order;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.ordering.application.checkout.CheckoutService;
import com.pcshop.ordering.application.port.out.CartPort;
import com.pcshop.ordering.application.view.OrderDetail;
import com.pcshop.ordering.domain.order.PaymentMethod;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;

/**
 * POST /orders: tính lại tiền từ giỏ hiện tại (CheckoutService, giống /checkout/preview), kiểm tra, ghi đơn PENDING
 * (OrderCommandService.place, một transaction kèm event order.created), rồi xóa giỏ. Hàng được giữ bất đồng bộ qua
 * Saga: client đọc lại GET /orders/{code} để thấy trạng thái tiếp theo.
 */
@Service
public class PlaceOrderService {

    /**
     * @param paymentMethod 1-COD, 2-VNPAY, 3-MOMO
     * @param expectedTotal tổng tiền client đang hiển thị (từ preview); khác số tính lại thì từ chối để khách xem lại
     */
    public record PlaceOrderCommand(Long addressId, String voucherCode, int paymentMethod, String note,
                                    BigDecimal expectedTotal) {
    }

    private final CheckoutService checkout;
    private final CartPort carts;
    private final OrderCommandService orders;

    public PlaceOrderService(CheckoutService checkout, CartPort carts, OrderCommandService orders) {
        this.checkout = checkout;
        this.carts = carts;
        this.orders = orders;
    }

    /**
     * @param requestId header Idempotency-Key (có thể null): cùng user gửi lại cùng key thì trả đơn đã tạo,
     *                  không tạo đơn thứ hai (kể cả hai request chạy song song: chỉ mục unique (user_id, request_id)).
     */
    public Mono<OrderDetail> place(AuthUser user, String token, PlaceOrderCommand command, String requestId) {
        if (requestId != null && (requestId.isBlank() || requestId.length() > 64)) {
            return Mono.error(new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key phải có 1–64 ký tự"));
        }
        PaymentMethod method = PaymentMethod.of(command.paymentMethod());
        Mono<OrderDetail> existing = requestId == null ? Mono.empty() : orders.findByRequestId(user.id(), requestId);
        return existing.switchIfEmpty(Mono.defer(() -> checkout.quote(user, token, command.voucherCode(), command.addressId())
                .flatMap(quote -> check(quote, command))
                .flatMap(quote -> orders.place(user, quote, method, command.note(), requestId))
                .onErrorResume(DuplicateKeyException.class, e -> requestId == null
                        ? Mono.error(e)
                        : orders.findByRequestId(user.id(), requestId))
                .flatMap(detail -> carts.clear(token).thenReturn(detail))));
    }

    private static Mono<CheckoutService.Quote> check(CheckoutService.Quote quote, PlaceOrderCommand command) {
        if (!quote.canPlaceOrder()) {
            return Mono.error(new BusinessException(ErrorCode.OUT_OF_STOCK,
                    "Có sản phẩm trong giỏ không mua được, vui lòng xem lại giỏ hàng", quote.warnings()));
        }
        boolean hasVoucher = command.voucherCode() != null && !command.voucherCode().isBlank();
        if (hasVoucher && (quote.voucher() == null || !quote.voucher().valid())) {
            String reason = quote.voucher() == null ? "Mã giảm giá không hợp lệ" : quote.voucher().reason();
            return Mono.error(new BusinessException(ErrorCode.VOUCHER_INVALID, reason));
        }
        if (command.expectedTotal() != null && command.expectedTotal().compareTo(quote.totalAmount()) != 0) {
            return Mono.error(new BusinessException(ErrorCode.CONFLICT,
                    "Tổng tiền đã thay đổi thành " + quote.totalAmount().stripTrailingZeros().toPlainString()
                            + "đ, vui lòng xem lại đơn hàng", quote));
        }
        return Mono.just(quote);
    }
}
