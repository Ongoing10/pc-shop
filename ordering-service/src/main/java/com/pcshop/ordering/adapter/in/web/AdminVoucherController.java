package com.pcshop.ordering.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.voucher.VoucherAppService;
import com.pcshop.ordering.domain.voucher.Voucher;
import com.pcshop.ordering.domain.voucher.VoucherTerms;
import com.pcshop.ordering.domain.voucher.VoucherType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Quản trị voucher (ADMIN). Không có DELETE: bảng có is_active nên "xóa" = PATCH .../active.
 * Sửa phải gửi kèm version (optimistic lock). Quy tắc hợp lệ của điều kiện nằm ở {@link VoucherTerms}.
 */
@RestController
@RequestMapping("/api/v1/admin/vouchers")
@PreAuthorize("hasRole('ADMIN')")
public class AdminVoucherController {

    /** Voucher cho màn admin. isActive: 1 bật, 0 tắt. */
    public record VoucherResponse(Long id, String code, String name, Integer type, BigDecimal value,
                                  BigDecimal maxDiscountAmount, BigDecimal minOrderAmount,
                                  List<String> applicableCategories, Integer usageLimit, Integer usedCount,
                                  Integer perUserLimit, LocalDateTime startAt, LocalDateTime endAt,
                                  Integer isActive, Long version, LocalDateTime createdAt, LocalDateTime updatedAt) {

        static VoucherResponse of(Voucher v) {
            VoucherTerms t = v.terms();
            return new VoucherResponse(v.id(), v.code(), t.name(), t.type().code(), t.value(),
                    t.maxDiscount() == null ? null : t.maxDiscount().amount(), t.minOrder().amount(), t.categories(),
                    t.usageLimit(), v.usedCount(), t.perUserLimit(), t.startAt(), t.endAt(), v.isActive() ? 1 : 0,
                    v.version(), v.createdAt(), v.updatedAt());
        }
    }

    public record CreateVoucherRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,50}$", message = "Mã 3-50 ký tự chữ, số, _ -") String code,
            @NotBlank String name, @NotNull Integer type, @NotNull @PositiveOrZero BigDecimal value,
            @Positive BigDecimal maxDiscountAmount, @PositiveOrZero BigDecimal minOrderAmount,
            List<String> applicableCategories, @Positive Integer usageLimit, @Positive Integer perUserLimit,
            LocalDateTime startAt, LocalDateTime endAt) {

        VoucherTerms terms() {
            return termsOf(name, type, value, maxDiscountAmount, minOrderAmount, applicableCategories, usageLimit,
                    perUserLimit, startAt, endAt);
        }
    }

    public record UpdateVoucherRequest(
            @NotBlank String name, @NotNull Integer type, @NotNull @PositiveOrZero BigDecimal value,
            @Positive BigDecimal maxDiscountAmount, @PositiveOrZero BigDecimal minOrderAmount,
            List<String> applicableCategories, @Positive Integer usageLimit, @Positive Integer perUserLimit,
            LocalDateTime startAt, LocalDateTime endAt, @NotNull Long version) {

        VoucherTerms terms() {
            return termsOf(name, type, value, maxDiscountAmount, minOrderAmount, applicableCategories, usageLimit,
                    perUserLimit, startAt, endAt);
        }
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record BulkActiveRequest(@NotEmpty List<Long> ids, @NotNull Boolean active) {
    }

    private final VoucherAppService service;

    public AdminVoucherController(VoucherAppService service) {
        this.service = service;
    }

    /** Tất cả voucher, kể cả đã ngừng hoạt động. */
    @GetMapping
    public Mono<ResponseData<List<VoucherResponse>>> list() {
        return service.listAll().map(VoucherResponse::of).collectList().map(ResponseData::success);
    }

    /** Chi tiết cho form sửa (kèm version để gửi lại khi PUT). */
    @GetMapping("/{id}")
    public Mono<ResponseData<VoucherResponse>> detail(@PathVariable Long id) {
        return service.find(id).map(VoucherResponse::of).map(ResponseData::success);
    }

    @PostMapping
    public Mono<ResponseData<VoucherResponse>> create(@Valid @RequestBody CreateVoucherRequest r) {
        return Mono.fromCallable(r::terms)
                .flatMap(terms -> service.create(r.code(), terms))
                .map(VoucherResponse::of)
                .map(ResponseData::success);
    }

    @PutMapping("/{id}")
    public Mono<ResponseData<VoucherResponse>> update(@PathVariable Long id, @Valid @RequestBody UpdateVoucherRequest r) {
        return Mono.fromCallable(r::terms)
                .flatMap(terms -> service.update(id, terms, r.version()))
                .map(VoucherResponse::of)
                .map(ResponseData::success);
    }

    @PatchMapping("/{id}/active")
    public Mono<ResponseData<VoucherResponse>> setActive(@PathVariable Long id, @Valid @RequestBody ActiveRequest r) {
        return service.setActive(id, r.active()).map(VoucherResponse::of).map(ResponseData::success);
    }

    /** Ngừng/mở nhiều voucher trong một transaction; id nào không tồn tại thì không đổi gì. */
    @PatchMapping("/bulk/active")
    public Mono<ResponseData<List<VoucherResponse>>> setActiveBulk(@Valid @RequestBody BulkActiveRequest r) {
        return service.setActiveAll(r.ids(), r.active())
                .map(list -> list.stream().map(VoucherResponse::of).toList())
                .map(ResponseData::success);
    }

    private static VoucherTerms termsOf(String name, Integer type, BigDecimal value, BigDecimal maxDiscount,
                                        BigDecimal minOrder, List<String> categories, Integer usageLimit,
                                        Integer perUserLimit, LocalDateTime startAt, LocalDateTime endAt) {
        return new VoucherTerms(name, VoucherType.of(type), value, Money.ofNullable(maxDiscount),
                Money.ofNullable(minOrder), categories, usageLimit, perUserLimit, startAt, endAt);
    }
}
