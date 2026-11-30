package com.pcshop.ordering.adapter.out.persistence;

import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.port.out.RefundRepository;
import com.pcshop.ordering.domain.payment.Refund;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Aggregate Refund trên bảng refunds. */
@Repository
class R2dbcRefundRepository implements RefundRepository {

    private final RefundRowRepository refunds;

    R2dbcRefundRepository(RefundRowRepository refunds) {
        this.refunds = refunds;
    }

    @Override
    public Mono<Refund> findById(Long id) {
        return refunds.findById(id).map(R2dbcRefundRepository::toDomain);
    }

    @Override
    public Mono<Boolean> existsForPayment(Long paymentId) {
        return refunds.existsByPaymentId(paymentId);
    }

    @Override
    public Mono<Refund> save(Refund r) {
        RefundRow row = new RefundRow();
        row.setId(r.id());
        row.setPaymentId(r.paymentId());
        row.setAmount(r.amount().amount());
        row.setReason(r.reason());
        row.setStatus(r.status().code());
        row.setProviderRefundId(r.providerRefundId());
        row.setCreatedBy(r.createdBy());
        row.setCreatedAt(r.createdAt());
        row.setUpdatedAt(r.updatedAt());
        return refunds.save(row).map(R2dbcRefundRepository::toDomain);
    }

    private static Refund toDomain(RefundRow r) {
        return Refund.restore(r.getId(), r.getPaymentId(), Money.of(r.getAmount()), r.getReason(),
                Refund.Status.of(r.getStatus()), r.getProviderRefundId(), r.getCreatedBy(), r.getCreatedAt(),
                r.getUpdatedAt());
    }
}
