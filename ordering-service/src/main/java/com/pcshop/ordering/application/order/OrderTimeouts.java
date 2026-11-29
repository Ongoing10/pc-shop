package com.pcshop.ordering.application.order;

import com.pcshop.ordering.application.port.out.OrderQueries;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDateTime;

/** Hạn thanh toán online ({@code pcshop.order.payment-timeout}): tìm các đơn đã quá hạn để hủy. */
@Service
public class OrderTimeouts {

    private final OrderQueries queries;
    private final Duration timeout;

    public OrderTimeouts(OrderQueries queries, @Value("${pcshop.order.payment-timeout:PT15M}") Duration timeout) {
        this.queries = queries;
        this.timeout = timeout;
    }

    /** Mã các đơn online chờ thanh toán đặt trước (bây giờ − hạn). */
    public Flux<String> overdueOrderCodes() {
        return queries.awaitingPaymentPlacedBefore(LocalDateTime.now().minus(timeout));
    }
}
