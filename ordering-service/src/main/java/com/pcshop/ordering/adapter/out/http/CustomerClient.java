package com.pcshop.ordering.adapter.out.http;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.ResponseData;
import com.pcshop.ordering.application.port.out.AddressBookPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/** Gọi sổ địa chỉ của customer-service thay mặt user (chuyển tiếp access token). */
@Component
class CustomerClient implements AddressBookPort {

    private static final Logger log = LoggerFactory.getLogger(CustomerClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final WebClient customer;

    CustomerClient(WebClient.Builder builder, @Value("${pcshop.services.customer}") String customerUrl) {
        this.customer = builder.clone().baseUrl(customerUrl).build();
    }

    @Override
    public Mono<Address> address(String token, long addressId) {
        return customer.get().uri("/api/v1/addresses")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ResponseData<List<Address>>>() {
                })
                .timeout(TIMEOUT)
                .onErrorMap(e -> {
                    log.warn("Không gọi được customer-service: {}", e.toString());
                    return new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR, "Không lấy được địa chỉ, thử lại sau");
                })
                .flatMap(r -> Mono.justOrEmpty(r.data().stream().filter(a -> a.id() == addressId).findFirst()))
                .switchIfEmpty(Mono.error(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                        "Địa chỉ giao hàng không tồn tại trong sổ địa chỉ của bạn")));
    }
}
