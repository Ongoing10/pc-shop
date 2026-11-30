package com.pcshop.ordering.application.port.out;

import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.payment.Payment;

/** Cổng thanh toán online (VNPay, hoặc trang giả lập khi chưa cấu hình khóa). */
public interface PaymentGatewayPort {

    /** URL chuyển trình duyệt tới để trả tiền, và tên cổng ("VNPAY" / "MOCK"). */
    record Redirect(String paymentUrl, String gateway) {
    }

    /** Không có cổng nào dùng được thì lỗi EXTERNAL_SERVICE_ERROR. */
    Redirect redirectFor(Order order, Payment payment, String clientIp);
}
