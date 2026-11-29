package com.pcshop.ordering.config;

import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.ShippingFeePolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

/**
 * Khối pcshop.shipping trong application.yml, dựng thành {@link ShippingFeePolicy} của domain (xem DomainConfig).
 */
@ConfigurationProperties(prefix = "pcshop.shipping")
public record ShippingProperties(List<String> innerProvinces, BigDecimal innerFee, BigDecimal outerFee,
                                 BigDecimal freeThreshold) {

    public ShippingProperties {
        innerProvinces = innerProvinces == null ? List.of() : List.copyOf(innerProvinces);
        innerFee = innerFee == null ? BigDecimal.valueOf(20000) : innerFee;
        outerFee = outerFee == null ? BigDecimal.valueOf(40000) : outerFee;
        freeThreshold = freeThreshold == null ? BigDecimal.valueOf(5000000) : freeThreshold;
    }

    public ShippingFeePolicy toPolicy() {
        return new ShippingFeePolicy(innerProvinces, Money.of(innerFee), Money.of(outerFee), Money.of(freeThreshold));
    }
}
