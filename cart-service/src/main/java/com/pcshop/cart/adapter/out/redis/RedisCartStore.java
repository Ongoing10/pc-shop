package com.pcshop.cart.adapter.out.redis;

import com.pcshop.cart.application.port.out.CartStore;
import org.springframework.data.redis.core.ReactiveHashOperations;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Giỏ hàng là một Redis Hash (sku → số lượng dạng chuỗi); cộng dồn bằng HINCRBY. */
@Component
class RedisCartStore implements CartStore {

    private final ReactiveStringRedisTemplate redis;

    RedisCartStore(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Mono<Map<String, Integer>> items(String cartKey) {
        return hash().entries(cartKey)
                .collectMap(Map.Entry::getKey, e -> Integer.parseInt(e.getValue()), LinkedHashMap::new);
    }

    @Override
    public Mono<Long> increment(String cartKey, String sku, int delta) {
        return hash().increment(cartKey, sku, delta);
    }

    @Override
    public Mono<Void> put(String cartKey, String sku, int quantity) {
        return hash().put(cartKey, sku, String.valueOf(quantity)).then();
    }

    @Override
    public Mono<Void> putAll(String cartKey, Map<String, Integer> quantities) {
        Map<String, String> values = new LinkedHashMap<>();
        quantities.forEach((sku, q) -> values.put(sku, String.valueOf(q)));
        return hash().putAll(cartKey, values).then();
    }

    @Override
    public Mono<Void> remove(String cartKey, String sku) {
        return hash().remove(cartKey, sku).then();
    }

    @Override
    public Mono<Boolean> contains(String cartKey, String sku) {
        return hash().hasKey(cartKey, sku);
    }

    @Override
    public Mono<Long> size(String cartKey) {
        return hash().size(cartKey);
    }

    @Override
    public Mono<Void> delete(String cartKey) {
        return redis.delete(cartKey).then();
    }

    @Override
    public Mono<Void> expire(String cartKey, Duration ttl) {
        return redis.expire(cartKey, ttl).then();
    }

    private ReactiveHashOperations<String, String, String> hash() {
        return redis.opsForHash();
    }
}
