package com.pcshop.ordering.application.port.out;

import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

/**
 * Giỏ hàng của user (cart-service, đã kèm giá và tồn kho), gọi thay mặt user bằng access token của request.
 * Kiểu dữ liệu dưới đây là mô hình của ordering (ACL), adapter dịch từ response của cart-service sang.
 */
public interface CartPort {

    record CartLine(String sku, int quantity, String productId, String name, String imageUrl,
                    String categoryCode, BigDecimal unitPrice, BigDecimal lineTotal, Integer available,
                    boolean purchasable, String message, Integer warrantyMonths) {
    }

    record Cart(List<CartLine> items, int totalQuantity, BigDecimal subtotal, List<String> warnings) {
    }

    Mono<Cart> cart(String token);

    /** Xóa giỏ sau khi đặt đơn. Không ném lỗi: đơn đã ghi rồi, giỏ còn sót thì khách tự xóa. */
    Mono<Void> clear(String token);
}
