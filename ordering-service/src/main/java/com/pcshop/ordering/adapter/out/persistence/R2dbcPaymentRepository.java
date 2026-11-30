package com.pcshop.ordering.adapter.out.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.port.out.PaymentQueries;
import com.pcshop.ordering.application.port.out.PaymentRepository;
import com.pcshop.ordering.application.view.PaymentView;
import com.pcshop.ordering.application.view.RefundSummary;
import com.pcshop.ordering.domain.order.PaymentMethod;
import com.pcshop.ordering.domain.payment.Payment;
import io.r2dbc.postgresql.codec.Json;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/** Aggregate Payment trên bảng payments, kèm read model thanh toán / hoàn tiền cho API. */
@Repository
class R2dbcPaymentRepository implements PaymentRepository, PaymentQueries {

    private final PaymentRowRepository payments;
    private final DatabaseClient db;
    private final ObjectMapper mapper;

    R2dbcPaymentRepository(PaymentRowRepository payments, DatabaseClient db, ObjectMapper mapper) {
        this.payments = payments;
        this.db = db;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ Payment

    @Override
    public Mono<Payment> findByCode(String paymentCode) {
        return payments.findByPaymentCode(paymentCode).map(R2dbcPaymentRepository::toDomain);
    }

    @Override
    public Mono<Payment> findById(Long id) {
        return payments.findById(id).map(R2dbcPaymentRepository::toDomain);
    }

    @Override
    public Mono<Long> countByOrder(Long orderId) {
        return payments.countByOrderId(orderId);
    }

    @Override
    public Mono<Payment> latestSucceeded(Long orderId) {
        return payments.findFirstByOrderIdAndStatusOrderByIdDesc(orderId, Payment.Status.SUCCESS.code())
                .map(R2dbcPaymentRepository::toDomain);
    }

    @Override
    public Mono<Payment> save(Payment p) {
        PaymentRow row = new PaymentRow();
        row.setId(p.id());
        row.setOrderId(p.orderId());
        row.setPaymentCode(p.paymentCode());
        row.setMethod(p.method().code());
        row.setAmount(p.amount().amount());
        row.setStatus(p.status().code());
        row.setProviderTransactionId(p.providerTransactionId());
        row.setBankCode(p.bankCode());
        row.setPaidAt(p.paidAt());
        row.setExpiredAt(p.expiredAt());
        row.setCreatedAt(p.createdAt());
        row.setUpdatedAt(p.updatedAt());
        if (p.id() == null) {
            row.setRawResponse(toJson(p.rawResponse()));
            return payments.save(row).map(R2dbcPaymentRepository::toDomain);
        }
        // raw_response chỉ ghi qua saveGatewayResult; dòng đã có thì giữ nguyên giá trị trong DB
        return payments.findById(p.id())
                .flatMap(existing -> {
                    row.setRawResponse(existing.getRawResponse());
                    return payments.save(row);
                })
                .map(R2dbcPaymentRepository::toDomain);
    }

    @Override
    public Mono<Boolean> saveGatewayResult(Payment p) {
        return payments.claimResult(p.id(), p.status().code(), p.providerTransactionId(), p.bankCode(),
                toJson(p.rawResponse()), p.paidAt()).map(rows -> rows > 0);
    }

    @Override
    public Mono<Void> expirePending(Long orderId) {
        return payments.expirePending(orderId).then();
    }

    private static Payment toDomain(PaymentRow r) {
        return Payment.restore(r.getId(), r.getOrderId(), r.getPaymentCode(), PaymentMethod.of(r.getMethod()),
                Money.of(r.getAmount()), Payment.Status.of(r.getStatus()), r.getProviderTransactionId(),
                r.getBankCode(), r.getPaidAt(), r.getExpiredAt(), r.getCreatedAt(), r.getUpdatedAt());
    }

    private Json toJson(Map<String, String> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return Json.of(mapper.writeValueAsString(raw));
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Read model

    @Override
    public Flux<PaymentView> byOrder(Long orderId) {
        return payments.findAllByOrderIdOrderByIdDesc(orderId).map(r -> new PaymentView(r.getId(), r.getOrderId(),
                r.getPaymentCode(), r.getMethod(), r.getAmount(), r.getStatus(), r.getProviderTransactionId(),
                r.getBankCode(), r.getPaidAt(), r.getExpiredAt(), r.getCreatedAt(), r.getUpdatedAt()));
    }

    @Override
    public Flux<RefundSummary> refunds(Integer status) {
        DatabaseClient.GenericExecuteSpec sql = db.sql("""
                SELECT r.id, o.code AS order_code, p.payment_code, p.method, r.amount, r.reason, r.status,
                       r.provider_refund_id, r.created_at, r.updated_at
                FROM refunds r JOIN payments p ON p.id = r.payment_id JOIN orders o ON o.id = p.order_id
                WHERE (:status IS NULL OR r.status = :status)
                ORDER BY r.id DESC LIMIT 500""");
        sql = status == null ? sql.bindNull("status", Integer.class) : sql.bind("status", status);
        return sql.map(row -> new RefundSummary(row.get("id", Long.class), row.get("order_code", String.class),
                        row.get("payment_code", String.class), row.get("method", Integer.class),
                        row.get("amount", BigDecimal.class), row.get("reason", String.class),
                        row.get("status", Integer.class), row.get("provider_refund_id", String.class),
                        row.get("created_at", LocalDateTime.class), row.get("updated_at", LocalDateTime.class)))
                .all();
    }
}
