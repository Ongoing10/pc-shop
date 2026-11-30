package com.pcshop.cart.adapter.out.http;

import com.pcshop.cart.application.port.out.ProductCatalogPort;
import com.pcshop.cart.domain.ProductSnapshot;
import com.pcshop.contracts.ResponseData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * ACL tới API nội bộ của catalog (POST /products/batch) và inventory (POST /inventory/batch), mỗi bên một request
 * cho cả giỏ. Hai API này công khai nên không cần chuyển token.
 */
@Component
class ProductLookupClient implements ProductCatalogPort {

    /** Phần cần dùng trong ProductSummary của catalog. */
    record ProductInfo(String productId, String sku, String name, String slug, String categoryCode,
                       BigDecimal price, BigDecimal originalPrice, String imageUrl, Integer status,
                       Integer warrantyMonths) {
    }

    record StockInfo(String sku, int available, boolean inStock) {
    }

    record SkusRequest(Collection<String> skus) {
    }

    /** Mã trạng thái "đang bán" của catalog. */
    private static final int ACTIVE = 2;
    private static final Logger log = LoggerFactory.getLogger(ProductLookupClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final WebClient catalog;
    private final WebClient inventory;

    ProductLookupClient(WebClient.Builder builder,
                        @Value("${pcshop.services.catalog}") String catalogUrl,
                        @Value("${pcshop.services.inventory}") String inventoryUrl) {
        this.catalog = builder.clone().baseUrl(catalogUrl).build();
        this.inventory = builder.clone().baseUrl(inventoryUrl).build();
    }

    @Override
    public Mono<Map<String, ProductSnapshot>> products(Collection<String> skus) {
        return catalog.post().uri("/api/v1/products/batch")
                .bodyValue(new SkusRequest(skus))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ResponseData<List<ProductInfo>>>() {
                })
                .timeout(TIMEOUT)
                .map(r -> r.data().stream().collect(Collectors.toMap(ProductInfo::sku, p -> new ProductSnapshot(
                        p.productId(), p.sku(), p.name(), p.slug(), p.categoryCode(), p.price(), p.imageUrl(),
                        p.status() != null && p.status() == ACTIVE, p.warrantyMonths()))))
                .doOnError(e -> log.warn("Không gọi được catalog-service: {}", e.toString()));
    }

    @Override
    public Mono<Map<String, Integer>> stock(Collection<String> skus) {
        return inventory.post().uri("/api/v1/inventory/batch")
                .bodyValue(new SkusRequest(skus))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ResponseData<List<StockInfo>>>() {
                })
                .timeout(TIMEOUT)
                .map(r -> r.data().stream().collect(Collectors.toMap(StockInfo::sku, StockInfo::available)))
                .doOnError(e -> log.warn("Không gọi được inventory-service: {}", e.toString()));
    }
}
