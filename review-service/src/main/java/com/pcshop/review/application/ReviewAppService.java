package com.pcshop.review.application;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.PageResponse;
import com.pcshop.review.application.port.out.ReviewPorts.CatalogPort;
import com.pcshop.review.application.port.out.ReviewPorts.PurchasePort;
import com.pcshop.review.application.port.out.ReviewPorts.ReviewEvents;
import com.pcshop.review.application.port.out.ReviewPorts.ReviewQueries;
import com.pcshop.review.application.port.out.ReviewPorts.ReviewRepository;
import com.pcshop.review.domain.RatingSummary;
import com.pcshop.review.domain.Review;
import com.pcshop.review.domain.ReviewStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Use case review: khách viết / sửa / gỡ review của mình, nhân viên kiểm duyệt và trả lời, thống kê điểm.
 * Quy tắc nằm trong aggregate {@link Review}. Tập review ĐÃ DUYỆT của sản phẩm đổi → event review.stats-changed;
 * trả lời → review.replied.
 */
@Service
public class ReviewAppService {

    public record Stats(String productId, String sku, double average, long count, Map<Integer, Long> distribution) {
    }

    private final ReviewRepository reviews;
    private final ReviewQueries queries;
    private final ReviewEvents events;
    private final CatalogPort catalog;
    private final PurchasePort purchases;

    public ReviewAppService(ReviewRepository reviews, ReviewQueries queries, ReviewEvents events, CatalogPort catalog,
                            PurchasePort purchases) {
        this.reviews = reviews;
        this.queries = queries;
        this.events = events;
        this.catalog = catalog;
        this.purchases = purchases;
    }

    // ------------------------------------------------------------------ khách

    /**
     * Sản phẩm phải tồn tại và đã công bố trong catalog; productId lấy theo sku (gửi kèm thì phải khớp).
     * Người viết có đơn HOÀN TẤT chứa SKU → review có nhãn "đã mua hàng" kèm mã đơn.
     */
    public Mono<ReviewView> write(AuthUser user, String token, String productId, String sku, int rating, String title,
                                  String content) {
        Mono<CatalogPort.ProductRef> product = catalog.product(sku)
                .switchIfEmpty(Mono.error(() -> new BusinessException(ErrorCode.BAD_REQUEST, "Sản phẩm không tồn tại: " + sku)));
        Mono<String> orderCode = purchases.completedOrderWith(token, sku).defaultIfEmpty("");
        return Mono.zip(product, orderCode)
                .flatMap(t -> {
                    CatalogPort.ProductRef p = t.getT1();
                    if (productId != null && !productId.isBlank() && !productId.equals(p.productId())) {
                        return Mono.error(new BusinessException(ErrorCode.BAD_REQUEST, "productId không khớp sku"));
                    }
                    String order = t.getT2().isEmpty() ? null : t.getT2();
                    // hiện công khai dưới review: họ tên, không dùng tên đăng nhập
                    return reviews.save(Review.write(p.productId(), p.sku(), user.id(), displayName(user), order,
                            rating, title, content, Instant.now()));
                })
                // uk_reviews_user_product_order: mỗi user một review còn hiệu lực cho một sản phẩm (theo đơn)
                .onErrorMap(DuplicateKeyException.class, e -> new BusinessException(ErrorCode.CONFLICT,
                        "Bạn đã đánh giá sản phẩm này; hãy sửa hoặc gỡ đánh giá cũ trước"))
                .map(ReviewView::of);
    }

    public Mono<ReviewView> edit(String id, AuthUser user, int rating, String title, String content) {
        return find(id).flatMap(r -> {
            r.edit(user.id(), rating, title, content, Instant.now());
            return reviews.save(r);
        }).map(ReviewView::of);
    }

    public Mono<ReviewView> withdraw(String id, AuthUser user) {
        return find(id).flatMap(r -> {
            boolean statsChanged = r.withdraw(user.id(), Instant.now());
            return reviews.save(r).flatMap(saved -> statsChanged
                    ? publishStats(saved.productId(), saved.sku()).thenReturn(saved)
                    : Mono.just(saved));
        }).map(ReviewView::of);
    }

    /** Một review: đã duyệt thì ai cũng xem được; còn lại chỉ người viết hoặc nhân viên. */
    public Mono<ReviewView> findVisible(String id, Mono<AuthUser> viewer) {
        return find(id).flatMap(r -> viewer.map(u -> r.isVisibleTo(u.id(), u.isStaff()))
                        .defaultIfEmpty(r.isVisibleTo(null, false))
                        .flatMap(visible -> visible
                                ? Mono.just(ReviewView.of(r))
                                : Mono.<ReviewView>error(BusinessException.notFound("review", id))));
    }

    public Mono<PageResponse<ReviewView>> listApproved(String productId, String sku, int page, int size) {
        requireProduct(productId, sku);
        return queries.approved(productId, sku, page, size);
    }

    /** Điểm trung bình, số lượt, phân bố 1–5 sao, chỉ tính review đã duyệt. */
    public Mono<Stats> stats(String productId, String sku) {
        requireProduct(productId, sku);
        return queries.approvedCountByStar(productId, sku).map(RatingSummary::of)
                .map(s -> new Stats(productId, sku, s.average(), s.count(), s.distribution()));
    }

    // ------------------------------------------------------------------ nhân viên

    public Mono<ReviewView> adminGet(String id) {
        return find(id).map(ReviewView::of);
    }

    public Mono<PageResponse<ReviewView>> adminSearch(Integer status, String productId, int page, int size) {
        return queries.adminSearch(status, productId, page, size);
    }

    public Mono<ReviewView> moderate(String id, ReviewStatus to) {
        return find(id).flatMap(r -> {
            r.moderate(to, Instant.now());
            return reviews.save(r).flatMap(saved -> publishStats(saved.productId(), saved.sku()).thenReturn(saved));
        }).map(ReviewView::of);
    }

    /**
     * Duyệt/từ chối nhiều review, "tất cả hoặc không": kiểm tra hết rồi mới ghi.
     * Mongo standalone không có transaction nên bước ghi không nguyên tử nếu Mongo lỗi giữa chừng.
     */
    public Mono<List<ReviewView>> moderateAll(List<String> ids, ReviewStatus to) {
        BulkErrors errors = BulkErrors.check(ids);
        return reviews.findAllById(ids).collectList().flatMap(found -> {
            ids.stream().filter(id -> found.stream().noneMatch(r -> r.id().equals(id)))
                    .forEach(id -> errors.add(id, "Không tìm thấy review"));
            found.forEach(r -> errors.tryRun(r.id(), () -> r.checkModeration(to)));
            errors.throwIfAny();
            Instant now = Instant.now();
            found.forEach(r -> r.moderate(to, now));
            found.sort(Comparator.comparing(r -> ids.indexOf(r.id())));
            Map<String, String> skuByProduct = new LinkedHashMap<>();
            found.forEach(r -> skuByProduct.putIfAbsent(r.productId(), r.sku()));
            return Flux.fromIterable(found).concatMap(reviews::save).map(ReviewView::of).collectList()
                    .flatMap(saved -> Flux.fromIterable(skuByProduct.entrySet())
                            .concatMap(e -> publishStats(e.getKey(), e.getValue()))
                            .then(Mono.just(saved)));
        });
    }

    public Mono<ReviewView> reply(String id, AuthUser staff, String content) {
        return find(id).flatMap(r -> {
            r.reply(staff.id(), content, Instant.now());
            return reviews.save(r).flatMap(saved -> events.replied(saved).thenReturn(saved));
        }).map(ReviewView::of);
    }

    // ------------------------------------------------------------------

    /** Thống kê sao hiện tại của sản phẩm → event (catalog ghi đè số tổng, nhận trùng vô hại). */
    private Mono<Void> publishStats(String productId, String sku) {
        return queries.approvedCountByStar(productId, null).map(RatingSummary::of)
                .flatMap(summary -> events.statsChanged(productId, sku, summary));
    }

    private Mono<Review> find(String id) {
        return reviews.findById(id).switchIfEmpty(Mono.error(() -> BusinessException.notFound("review", id)));
    }

    private static void requireProduct(String productId, String sku) {
        boolean byId = productId != null && !productId.isBlank();
        boolean bySku = sku != null && !sku.isBlank();
        if (!byId && !bySku) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Cần productId hoặc sku");
        }
    }

    /** Họ tên trong token; tài khoản chưa khai tên thì "Khách hàng" (không lộ tên đăng nhập). */
    private static String displayName(AuthUser user) {
        return user.displayName() == null || user.displayName().isBlank() ? "Khách hàng" : user.displayName();
    }
}
