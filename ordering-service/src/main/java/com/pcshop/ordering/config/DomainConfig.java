package com.pcshop.ordering.config;

import com.pcshop.ordering.domain.order.ShippingFeePolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Đưa các policy của domain (Java thuần, không annotation) vào Spring. */
@Configuration
public class DomainConfig {

    @Bean
    ShippingFeePolicy shippingFeePolicy(ShippingProperties properties) {
        return properties.toPolicy();
    }
}
