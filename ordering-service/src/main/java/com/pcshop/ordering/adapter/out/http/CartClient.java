package com.pcshop.ordering.adapter.out.http;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.ResponseData;
import com.pcshop.ordering.application.port.out.CartPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Gọi cart-service thay mặt user (chuyển tiếp access token, nên cart-service vẫn tự kiểm tra quyền sở hữu).
 * Response của cart-service trùng hình dạng với {@link CartPort.Cart} nên đọc thẳng vào kiểu của port.
 */
@Component
class CartClient implements CartPort {

    private static final Logger log = LoggerFactory.getLogger(CartClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final WebClient cart;

    CartClient(WebClient.Builder builder, @Value("${pcshop.services.cart}") String cartUrl) {
        this.cart = builder.clone().baseUrl(cartUrl).build();
    }

    @Override
    public Mono<Cart> cart(String token) {
        return cart.get().uri("/api/v1/cart")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ResponseData<Cart>>() {
                })
                .timeout(TIMEOUT)
                .map(ResponseData::data)
                .onErrorMap(e -> !(e instanceof BusinessException), e -> {
                    log.warn("Không gọi được cart-service: {}", e.toString());
                    return new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR, "Không lấy được giỏ hàng, thử lại sau");
                });
    }

    /** Đơn chỉ đặt được khi mọi món trong giỏ đều mua được, nên đơn chứa cả giỏ: xóa hết. */
    @Override
    public Mono<Void> clear(String token) {
        return cart.delete().uri("/api/v1/cart")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity()
                .timeout(TIMEOUT)
                .then()
                .onErrorResume(e -> {
                    log.warn("Không xóa được giỏ hàng sau khi đặt đơn: {}", e.toString());
                    return Mono.empty();
                });
    }
}
