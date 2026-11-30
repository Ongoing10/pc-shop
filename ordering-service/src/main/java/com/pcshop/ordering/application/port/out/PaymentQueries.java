package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.application.view.PaymentView;
import com.pcshop.ordering.application.view.RefundSummary;
import reactor.core.publisher.Flux;

/** Read model thanh toán / hoàn tiền cho API. */
public interface PaymentQueries {

    /** Các lần thanh toán của đơn, mới nhất trước. */
    Flux<PaymentView> byOrder(Long orderId);

    /** Yêu cầu hoàn tiền kèm mã đơn / mã thanh toán, mới nhất trước; status null = tất cả. */
    Flux<RefundSummary> refunds(Integer status);
}
