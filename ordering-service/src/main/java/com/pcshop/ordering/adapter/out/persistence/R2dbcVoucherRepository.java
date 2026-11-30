package com.pcshop.ordering.adapter.out.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.port.out.VoucherRepository;
import com.pcshop.ordering.domain.voucher.Voucher;
import com.pcshop.ordering.domain.voucher.VoucherTerms;
import com.pcshop.ordering.domain.voucher.VoucherType;
import com.pcshop.ordering.domain.voucher.VoucherUsage;
import io.r2dbc.postgresql.codec.Json;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Aggregate Voucher trên bảng vouchers (danh mục áp dụng ở cột JSONB) và voucher_usages. */
@Repository
class R2dbcVoucherRepository implements VoucherRepository {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final VoucherRowRepository vouchers;
    private final VoucherUsageRowRepository usages;
    private final ObjectMapper mapper;

    R2dbcVoucherRepository(VoucherRowRepository vouchers, VoucherUsageRowRepository usages, ObjectMapper mapper) {
        this.vouchers = vouchers;
        this.usages = usages;
        this.mapper = mapper;
    }

    @Override
    public Mono<Voucher> findByCode(String code) {
        return vouchers.findByCode(code).map(this::toDomain);
    }

    @Override
    public Mono<Voucher> findById(Long id) {
        return vouchers.findById(id).map(this::toDomain);
    }

    @Override
    public Flux<Voucher> findAllById(Collection<Long> ids) {
        return vouchers.findAllById(ids).map(this::toDomain);
    }

    @Override
    public Flux<Voucher> findAll() {
        return vouchers.findAllByOrderByIdDesc().map(this::toDomain);
    }

    @Override
    public Flux<Voucher> findActive() {
        return vouchers.findAllByIsActiveOrderByIdDesc(1).map(this::toDomain);
    }

    @Override
    public Mono<Boolean> existsByCode(String code) {
        return vouchers.existsByCode(code);
    }

    @Override
    public Mono<Voucher> save(Voucher v) {
        Mono<VoucherRow> row = v.id() == null
                ? Mono.just(new VoucherRow())
                // nạp lại dòng để giữ cột audit created_*; version của aggregate quyết định optimistic lock
                : vouchers.findById(v.id()).switchIfEmpty(Mono.error(() -> BusinessException.notFound("voucher", v.id())));
        return row.flatMap(r -> {
            VoucherTerms t = v.terms();
            r.setCode(v.code());
            r.setName(t.name());
            r.setType(t.type().code());
            r.setValue(t.value());
            r.setMaxDiscountAmount(t.maxDiscount() == null ? null : t.maxDiscount().amount());
            r.setMinOrderAmount(t.minOrder().amount());
            r.setApplicableCategories(toJson(t.categories()));
            r.setUsageLimit(t.usageLimit());
            r.setUsedCount(v.usedCount());
            r.setPerUserLimit(t.perUserLimit());
            r.setStartAt(t.startAt());
            r.setEndAt(t.endAt());
            r.setIsActive(v.isActive() ? 1 : 0);
            r.setVersion(v.version());
            return vouchers.save(r);
        }).map(this::toDomain);
    }

    @Override
    public Mono<Long> countUsages(Long voucherId, UUID userId) {
        return usages.countByVoucherIdAndUserId(voucherId, userId);
    }

    @Override
    public Mono<Void> saveUsage(VoucherUsage usage) {
        VoucherUsageRow row = new VoucherUsageRow();
        row.setVoucherId(usage.voucherId());
        row.setOrderId(usage.orderId());
        row.setUserId(usage.userId());
        row.setDiscountAmount(usage.discount().amount());
        row.setCreatedAt(usage.createdAt());
        return usages.save(row).then();
    }

    @Override
    public Mono<VoucherUsage> findUsageByOrder(Long orderId) {
        return usages.findByOrderId(orderId).map(u -> new VoucherUsage(u.getId(), u.getVoucherId(), u.getOrderId(),
                u.getUserId(), Money.of(u.getDiscountAmount()), u.getCreatedAt()));
    }

    @Override
    public Mono<Void> deleteUsage(VoucherUsage usage) {
        return usages.deleteById(usage.id());
    }

    private Voucher toDomain(VoucherRow r) {
        VoucherTerms terms = new VoucherTerms(r.getName(), VoucherType.of(r.getType()), r.getValue(),
                Money.ofNullable(r.getMaxDiscountAmount()), Money.ofNullable(r.getMinOrderAmount()), categories(r),
                r.getUsageLimit(), r.getPerUserLimit(), r.getStartAt(), r.getEndAt());
        return Voucher.restore(r.getId(), r.getCode(), terms, r.getUsedCount() == null ? 0 : r.getUsedCount(),
                Integer.valueOf(1).equals(r.getIsActive()), r.getVersion(), r.getCreatedAt(), r.getUpdatedAt());
    }

    private List<String> categories(VoucherRow r) {
        Json json = r.getApplicableCategories();
        if (json == null) {
            return List.of();
        }
        try {
            List<String> list = mapper.readValue(json.asString(), STRING_LIST);
            return list == null ? List.of() : list;
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "applicable_categories của voucher " + r.getCode() + " không hợp lệ");
        }
    }

    private Json toJson(List<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return null;
        }
        try {
            return Json.of(mapper.writeValueAsString(categories));
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Danh sách danh mục không hợp lệ");
        }
    }
}
