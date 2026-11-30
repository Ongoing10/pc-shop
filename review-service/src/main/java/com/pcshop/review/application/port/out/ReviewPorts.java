package com.pcshop.review.application.port.out;

import com.pcshop.contracts.PageResponse;
import com.pcshop.review.application.ReviewView;
import com.pcshop.review.domain.RatingSummary;
import com.pcshop.review.domain.Review;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.Map;

/** Port của review-service. */
public final class ReviewPorts {

    private ReviewPorts() {
    }

    /** Lưu / nạp aggregate Review. */
    public interface ReviewRepository {

        Mono<Review> findById(String id);

        Flux<Review> findAllById(Collection<String> ids);

        /** Mỗi user một review còn hiệu lực cho một sản phẩm: trùng thì DuplicateKeyException. */
        Mono<Review> save(Review review);
    }

    /** Read model: danh sách và số review theo sao. */
    public interface ReviewQueries {

        /** Đã duyệt, theo productId hoặc sku (một trong hai), mới nhất trước. */
        Mono<PageResponse<ReviewView>> approved(String productId, String sku, int page, int size);

        Mono<PageResponse<ReviewView>> adminSearch(Integer status, String productId, int page, int size);

        /** Số review ĐÃ DUYỆT theo số sao, theo productId hoặc sku. */
        Mono<Map<Integer, Long>> approvedCountByStar(String productId, String sku);
    }

    /** Integration event ra ngoài (outbox). */
    public interface ReviewEvents {

        /** Thống kê sao mới của sản phẩm (catalog ghi đè rating_avg / rating_count). */
        Mono<Void> statsChanged(String productId, String sku, RatingSummary summary);

        /** Cửa hàng trả lời review (notification báo người viết). */
        Mono<Void> replied(Review review);
    }

    /** Sản phẩm trên catalog (bounded context khác). */
    public interface CatalogPort {

        record ProductRef(String productId, String sku, String name) {
        }

        /** Sản phẩm đã công bố theo SKU; rỗng nếu không có. Catalog lỗi → 502. */
        Mono<ProductRef> product(String sku);
    }

    /** Lịch sử mua hàng trên ordering (gọi thay mặt user bằng access token). */
    public interface PurchasePort {

        /** Mã đơn HOÀN TẤT gần nhất chứa SKU; rỗng nếu chưa mua hoặc ordering lỗi (không chặn viết review). */
        Mono<String> completedOrderWith(String token, String sku);
    }
}
