package com.pcshop.ordering.adapter.vnpay;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.ordering.application.port.out.PaymentGatewayPort;
import com.pcshop.ordering.config.PaymentProperties;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.PaymentMethod;
import com.pcshop.ordering.domain.payment.Payment;
import org.springframework.stereotype.Component;

/**
 * Chọn cổng cho một lần thanh toán: VNPay khi đơn chọn VNPay và đã cấu hình khóa; còn lại (MoMo chưa tích hợp,
 * hoặc chưa có khóa VNPay) dùng trang giả lập nếu pcshop.payment.mock-enabled = true.
 */
@Component
class PaymentGatewayAdapter implements PaymentGatewayPort {

    private final VnpayClient vnpay;
    private final PaymentProperties properties;

    PaymentGatewayAdapter(VnpayClient vnpay, PaymentProperties properties) {
        this.vnpay = vnpay;
        this.properties = properties;
    }

    @Override
    public Redirect redirectFor(Order order, Payment payment, String clientIp) {
        if (order.paymentMethod() == PaymentMethod.VNPAY && properties.vnpay().configured()) {
            String url = vnpay.payUrl(properties.vnpay(), payment.paymentCode(), payment.amount().amount(),
                    "Thanh toan don hang " + order.code(), clientIp, payment.expiredAt(),
                    properties.publicBaseUrl() + "/api/v1/payments/vnpay/return");
            return new Redirect(url, "VNPAY");
        }
        if (!properties.mockEnabled()) {
            throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR, "Chưa cấu hình cổng thanh toán");
        }
        return new Redirect(properties.publicBaseUrl() + "/api/v1/payments/mock/" + payment.paymentCode(), "MOCK");
    }
}
