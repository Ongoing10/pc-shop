package com.pcshop.cart.application.port.out;

import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

/**
 * Kho giỏ hàng (Redis Hash: sku → số lượng). Các lệnh đều nguyên tử ở phía kho, nên hai request cùng lúc
 * không đè nhau. {@code cartKey} do application dựng (giỏ tài khoản hoặc giỏ khách vãng lai).
 */
public interface CartStore {

    /** Theo thứ tự thêm vào. */
    Mono<Map<String, Integer>> items(String cartKey);

    /** Cộng (âm = trừ) số lượng một SKU, trả tổng mới. */
    Mono<Long> increment(String cartKey, String sku, int delta);

    Mono<Void> put(String cartKey, String sku, int quantity);

    /** Ghi nhiều SKU một lệnh. */
    Mono<Void> putAll(String cartKey, Map<String, Integer> quantities);

    Mono<Void> remove(String cartKey, String sku);

    Mono<Boolean> contains(String cartKey, String sku);

    Mono<Long> size(String cartKey);

    Mono<Void> delete(String cartKey);

    /** Gia hạn giỏ khách vãng lai. */
    Mono<Void> expire(String cartKey, Duration ttl);
}
