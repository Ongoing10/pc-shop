package com.pcshop.ordering.adapter.in.scheduler;

import com.pcshop.ordering.application.order.OrderCommandService;
import com.pcshop.ordering.application.order.OrderTimeouts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Mỗi phút hủy các đơn online chờ thanh toán quá {@code pcshop.order.payment-timeout} (mặc định 15 phút).
 * Hủy đi qua Order.expireUnpaid nên cũng trả lượt voucher và phát order.cancelled (inventory nhả hàng).
 * Ordering là bên DUY NHẤT quyết định hết hạn; inventory không tự nhả hàng của đơn còn sống.
 */
@Component
public class OrderTimeoutJob {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutJob.class);

    private final OrderTimeouts timeouts;
    private final OrderCommandService commands;

    public OrderTimeoutJob(OrderTimeouts timeouts, OrderCommandService commands) {
        this.timeouts = timeouts;
        this.commands = commands;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void cancelUnpaid() {
        timeouts.overdueOrderCodes()
                .concatMap(code -> commands.expireUnpaid(code)
                        .doOnNext(o -> log.info("Hủy đơn {} vì quá hạn thanh toán", o.code()))
                        .onErrorResume(e -> {
                            log.warn("Không hủy được đơn quá hạn {}: {}", code, e.toString());
                            return Mono.empty();
                        }))
                .then()
                .block();
    }
}
