package com.pcshop.ordering.domain.payment;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.Order;
import com.pcshop.ordering.domain.order.PaymentMethod;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Aggregate một lần thanh toán: mỗi lần khách bấm "Thanh toán" là một Payment (paymentCode = vnp_TxnRef gửi cổng).
 * Đơn COD hoàn tất / nhân viên xác nhận tay cũng có một Payment SUCCESS để đối soát và hoàn tiền khi trả hàng.
 * Tham chiếu đơn bằng id (aggregate khác), KHÔNG xóa (dữ liệu đối soát).
 */
public final class Payment {

    public enum Status {
        PENDING(1), SUCCESS(2), FAILED(3), EXPIRED(4), REFUNDED(5);

        private final int code;

        Status(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        public static Status of(int code) {
            for (Status s : values()) {
                if (s.code == code) {
                    return s;
                }
            }
            throw DomainException.rule("Trạng thái lần thanh toán không hợp lệ: " + code);
        }
    }

    /** Kết quả ghi thông báo của cổng thanh toán. */
    public enum ResultOutcome { RECORDED, ALREADY_PROCESSED, AMOUNT_MISMATCH }

    private final Long id;
    private final Long orderId;
    private final String paymentCode;
    private final PaymentMethod method;
    private final Money amount;
    private Status status;
    private String providerTransactionId;
    private String bankCode;
    private LocalDateTime paidAt;
    private final LocalDateTime expiredAt;
    private Map<String, String> rawResponse;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** Trạng thái lúc nạp, để biết tiền về sau khi lần thanh toán đã hết hạn. */
    private final Status loadedStatus;

    private Payment(Long id, Long orderId, String paymentCode, PaymentMethod method, Money amount, Status status,
                    String providerTransactionId, String bankCode, LocalDateTime paidAt, LocalDateTime expiredAt,
                    Map<String, String> rawResponse, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.orderId = orderId;
        this.paymentCode = paymentCode;
        this.method = method;
        this.amount = amount;
        this.status = status;
        this.providerTransactionId = providerTransactionId;
        this.bankCode = bankCode;
        this.paidAt = paidAt;
        this.expiredAt = expiredAt;
        this.rawResponse = rawResponse;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.loadedStatus = status;
    }

    /** Lần thanh toán online thứ {@code attempt} của đơn: mã &lt;mã đơn&gt;-&lt;lần&gt;, PENDING đến {@code expiresAt}. */
    public static Payment start(Order order, long attempt, LocalDateTime expiresAt, LocalDateTime now) {
        return new Payment(null, order.id(), order.code() + "-" + String.format("%02d", attempt), order.paymentMethod(),
                order.total(), Status.PENDING, null, null, null, expiresAt, null, now, now);
    }

    /** COD giao xong: tiền mặt đã thu. */
    public static Payment cashOnDelivery(Order order, LocalDateTime now) {
        return succeeded(order, "COD-" + order.code(), PaymentMethod.COD, now);
    }

    /** Nhân viên xác nhận tay "đã thanh toán" (chuyển khoản, trả tại quầy...). */
    public static Payment confirmedManually(Order order, LocalDateTime now) {
        return succeeded(order, "MANUAL-" + order.code(), order.paymentMethod(), now);
    }

    private static Payment succeeded(Order order, String code, PaymentMethod method, LocalDateTime now) {
        return new Payment(null, order.id(), code, method, order.total(), Status.SUCCESS, null, null, now, null, null,
                now, now);
    }

    public static Payment restore(Long id, Long orderId, String paymentCode, PaymentMethod method, Money amount,
                                  Status status, String providerTransactionId, String bankCode, LocalDateTime paidAt,
                                  LocalDateTime expiredAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Payment(id, orderId, paymentCode, method, amount, status, providerTransactionId, bankCode, paidAt,
                expiredAt, null, createdAt, updatedAt);
    }

    /**
     * Ghi kết quả cổng báo về. Chỉ lần thanh toán còn PENDING/EXPIRED mới nhận kết quả; gọi lại (IPN + return URL,
     * cổng gửi lại) thì {@link ResultOutcome#ALREADY_PROCESSED}.
     *
     * @param reportedAmount số tiền cổng báo đã thu (null = không kiểm tra, dùng cho cổng giả lập)
     */
    public ResultOutcome recordGatewayResult(boolean success, Money reportedAmount, String providerTransactionId,
                                             String bankCode, Map<String, String> raw, LocalDateTime now) {
        if (status != Status.PENDING && status != Status.EXPIRED) {
            return ResultOutcome.ALREADY_PROCESSED;
        }
        if (reportedAmount != null && !reportedAmount.equals(amount)) {
            return ResultOutcome.AMOUNT_MISMATCH;
        }
        status = success ? Status.SUCCESS : Status.FAILED;
        this.providerTransactionId = providerTransactionId;
        this.bankCode = bankCode;
        this.rawResponse = raw == null || raw.isEmpty() ? null : Map.copyOf(raw);
        this.paidAt = success ? now : null;
        this.updatedAt = now;
        return ResultOutcome.RECORDED;
    }

    /** Lần thanh toán đã hết hạn (đơn bị hủy) trước khi cổng báo kết quả. */
    public boolean wasExpiredBeforeResult() {
        return loadedStatus == Status.EXPIRED;
    }

    public void markRefunded(LocalDateTime now) {
        status = Status.REFUNDED;
        updatedAt = now;
    }

    public boolean isSucceeded() {
        return status == Status.SUCCESS;
    }

    public Long id() { return id; }
    public Long orderId() { return orderId; }
    public String paymentCode() { return paymentCode; }
    public PaymentMethod method() { return method; }
    public Money amount() { return amount; }
    public Status status() { return status; }
    public String providerTransactionId() { return providerTransactionId; }
    public String bankCode() { return bankCode; }
    public LocalDateTime paidAt() { return paidAt; }
    public LocalDateTime expiredAt() { return expiredAt; }
    public Map<String, String> rawResponse() { return rawResponse; }
    public LocalDateTime createdAt() { return createdAt; }
    public LocalDateTime updatedAt() { return updatedAt; }
}
