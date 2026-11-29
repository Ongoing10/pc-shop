package com.pcshop.ordering.application.voucher;

import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.application.port.out.VoucherRepository;
import com.pcshop.ordering.domain.voucher.Voucher;
import com.pcshop.ordering.domain.voucher.VoucherTerms;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Use case voucher: kiểm tra mã và tính tiền giảm (POST /vouchers/validate, /checkout/preview, /orders),
 * ghi / trả lượt dùng khi đặt / hủy đơn, và quản trị voucher. Quy tắc nằm trong aggregate {@link Voucher}.
 */
@Service
public class VoucherAppService {

    /**
     * Kết quả kiểm tra (trả cho client).
     * @param discountAmount số tiền giảm trên tiền hàng (voucher miễn phí vận chuyển: 0, xem freeShipping)
     */
    public record Evaluation(boolean valid, String code, String name, Integer type, BigDecimal discountAmount,
                             boolean freeShipping, String reason) {

        static Evaluation invalid(String code, String reason) {
            return new Evaluation(false, code, null, null, BigDecimal.ZERO, false, reason);
        }
    }

    private final VoucherRepository vouchers;

    public VoucherAppService(VoucherRepository vouchers) {
        this.vouchers = vouchers;
    }

    // ------------------------------------------------------------------ Khách hàng / checkout

    /** Kiểm tra theo tổng tiền hàng (không có chi tiết từng dòng): cả subtotal được tính là đủ điều kiện. */
    public Mono<Evaluation> validate(String code, UUID userId, BigDecimal subtotal, Collection<String> categories) {
        return evaluate(code, userId, subtotal, subtotal, categories);
    }

    /**
     * @param eligibleSubtotal phần tiền hàng thuộc danh mục voucher áp dụng (bằng subtotal nếu voucher không giới hạn danh mục)
     */
    public Mono<Evaluation> evaluate(String code, UUID userId, BigDecimal subtotal, BigDecimal eligibleSubtotal,
                                     Collection<String> categories) {
        String normalized = Voucher.normalize(code);
        return vouchers.findByCode(normalized)
                .flatMap(v -> usedBy(v, userId).map(used -> v.rejectionFor(Money.of(subtotal), categories, used,
                                LocalDateTime.now())
                        .map(reason -> Evaluation.invalid(v.code(), reason))
                        .orElseGet(() -> new Evaluation(true, v.code(), v.terms().name(), v.terms().type().code(),
                                v.discountFor(Money.of(eligibleSubtotal)).amount(), v.isFreeShipping(), null))))
                .defaultIfEmpty(Evaluation.invalid(normalized, "Mã giảm giá không tồn tại"));
    }

    /** Danh mục voucher áp dụng; rỗng = mọi danh mục (mã không tồn tại cũng trả rỗng, evaluate sẽ báo lỗi). */
    public Mono<List<String>> applicableCategories(String code) {
        return vouchers.findByCode(Voucher.normalize(code)).map(v -> v.terms().categories()).defaultIfEmpty(List.of());
    }

    /** Voucher dùng được ngay lúc này (danh sách hiện cho khách). */
    public Flux<Voucher> available() {
        LocalDateTime now = LocalDateTime.now();
        return vouchers.findActive().filter(v -> v.isAvailableAt(now));
    }

    /**
     * Ghi một lượt dùng cho đơn {@code orderId} (gọi trong transaction đặt đơn). Hai đơn ghi cùng lúc thì version
     * của voucher làm đơn sau lỗi 409, không vượt usage_limit / per_user_limit.
     */
    public Mono<Void> recordUsage(String code, Long orderId, UUID userId, Money discount) {
        return vouchers.findByCode(code)
                .switchIfEmpty(Mono.error(() -> new BusinessException(ErrorCode.VOUCHER_INVALID, "Mã giảm giá không tồn tại")))
                .flatMap(v -> usedBy(v, userId).flatMap(used -> {
                    Voucher.UsageResult result = v.use(orderId, userId, used, discount, LocalDateTime.now());
                    if (!result.accepted()) {
                        return Mono.error(new BusinessException(ErrorCode.VOUCHER_INVALID, result.rejection()));
                    }
                    return vouchers.save(v).then(vouchers.saveUsage(result.usage()));
                }));
    }

    /** Đơn bị hủy: trả lại lượt dùng voucher. Đơn không dùng mã: bỏ qua. */
    public Mono<Void> releaseUsage(Long orderId) {
        return vouchers.findUsageByOrder(orderId)
                .flatMap(usage -> vouchers.findById(usage.voucherId())
                        .flatMap(v -> {
                            v.release();
                            return vouchers.save(v);
                        })
                        .then(vouchers.deleteUsage(usage)));
    }

    private Mono<Long> usedBy(Voucher v, UUID userId) {
        return v.limitsPerUser() && userId != null ? vouchers.countUsages(v.id(), userId) : Mono.just(0L);
    }

    // ------------------------------------------------------------------ Quản trị

    public Flux<Voucher> listAll() {
        return vouchers.findAll();
    }

    public Mono<Voucher> find(Long id) {
        return vouchers.findById(id).switchIfEmpty(Mono.error(() -> BusinessException.notFound("voucher", id)));
    }

    public Mono<Voucher> create(String code, VoucherTerms terms) {
        Voucher voucher = Voucher.create(code, terms);
        return vouchers.existsByCode(voucher.code())
                .flatMap(exists -> exists
                        ? Mono.error(new BusinessException(ErrorCode.CONFLICT, "Mã voucher đã tồn tại"))
                        : vouchers.save(voucher));
    }

    /** {@code version}: bản client đang sửa; khác bản trong DB thì 409 (người khác vừa sửa). */
    public Mono<Voucher> update(Long id, VoucherTerms terms, Long version) {
        return find(id).flatMap(v -> {
            if (!v.version().equals(version)) {
                return Mono.error(new BusinessException(ErrorCode.CONFLICT,
                        "Voucher đã bị người khác thay đổi, vui lòng tải lại"));
            }
            v.update(terms);
            return vouchers.save(v);
        });
    }

    public Mono<Voucher> setActive(Long id, boolean active) {
        return find(id).flatMap(v -> {
            toggle(v, active);
            return vouchers.save(v);
        });
    }

    /** Ngừng/mở nhiều voucher trong một transaction; id nào không tồn tại thì không đổi gì. */
    @Transactional
    public Mono<List<Voucher>> setActiveAll(List<Long> ids, boolean active) {
        BulkErrors errors = BulkErrors.check(ids);
        return vouchers.findAllById(ids).collectList().flatMap(found -> {
            ids.stream().filter(id -> found.stream().noneMatch(v -> v.id().equals(id)))
                    .forEach(id -> errors.add(id, "Không tìm thấy voucher"));
            errors.throwIfAny();
            found.forEach(v -> toggle(v, active));
            return Flux.fromIterable(found).concatMap(vouchers::save).collectList();
        });
    }

    private static void toggle(Voucher v, boolean active) {
        if (active) {
            v.activate();
        } else {
            v.deactivate();
        }
    }
}
