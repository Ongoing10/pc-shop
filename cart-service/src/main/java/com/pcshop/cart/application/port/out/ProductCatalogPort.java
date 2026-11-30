package com.pcshop.cart.application.port.out;

import com.pcshop.cart.domain.ProductSnapshot;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.Map;

/**
 * Sản phẩm (catalog-service) và tồn kho (inventory-service) cho cả giỏ, mỗi bên một request (tránh N+1).
 * Service lỗi / không chạy thì trả Mono lỗi để bên gọi quyết định.
 */
public interface ProductCatalogPort {

    /** SKU → sản phẩm đã công bố; SKU không có trong map là không tồn tại. */
    Mono<Map<String, ProductSnapshot>> products(Collection<String> skus);

    /** SKU → số có thể bán ở mọi kho. */
    Mono<Map<String, Integer>> stock(Collection<String> skus);
}
