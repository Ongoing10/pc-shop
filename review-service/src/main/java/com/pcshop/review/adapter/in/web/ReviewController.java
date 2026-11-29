package com.pcshop.review.adapter.in.web;

import com.pcshop.common.webflux.security.CurrentUser;
import com.pcshop.contracts.PageResponse;
import com.pcshop.contracts.ResponseData;
import com.pcshop.review.application.ReviewAppService;
import com.pcshop.review.application.ReviewView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Review phía khách. GET danh sách và thống kê công khai (khai trong pcshop.security.public-get-paths).
 * Kiểm duyệt: AdminReviewController.
 * TODO: tóm tắt review bằng AI (review_summaries).
 */
@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

    /** productId không bắt buộc: service tự lấy theo sku từ catalog; nếu gửi thì phải khớp sku. */
    public record CreateReviewRequest(String productId, @NotBlank String sku,
                                      @Min(1) @Max(5) int rating, @Size(max = 200) String title,
                                      @Size(max = 5000) String content) {
    }

    public record UpdateReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 200) String title,
                                      @Size(max = 5000) String content) {
    }

    private final ReviewAppService service;

    public ReviewController(ReviewAppService service) {
        this.service = service;
    }

    /** Công khai: review đã duyệt của một sản phẩm (productId hoặc sku), mới nhất trước, phân trang. */
    @GetMapping
    public Mono<ResponseData<PageResponse<ReviewView>>> byProduct(@RequestParam(required = false) String productId,
                                                                 @RequestParam(required = false) String sku,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "10") int size) {
        return service.listApproved(productId, sku, page, size).map(ResponseData::success);
    }

    /** Một review: đã duyệt thì công khai; chưa duyệt chỉ người viết hoặc nhân viên xem được. */
    @GetMapping("/{id}")
    public Mono<ResponseData<ReviewView>> detail(@PathVariable String id) {
        return service.findVisible(id, CurrentUser.get()).map(ResponseData::success);
    }

    /** Công khai: điểm trung bình, số lượt, phân bố 1–5 sao (chỉ review APPROVED). */
    @GetMapping("/stats")
    public Mono<ResponseData<ReviewAppService.Stats>> stats(@RequestParam(required = false) String productId,
                                                           @RequestParam(required = false) String sku) {
        return service.stats(productId, sku).map(ResponseData::success);
    }

    /** Người viết có đơn HOÀN TẤT chứa SKU → review có nhãn "đã mua hàng" (orderCode = đơn đó). */
    @PostMapping
    public Mono<ResponseData<ReviewView>> create(@Valid @RequestBody CreateReviewRequest r) {
        return Mono.zip(CurrentUser.require(), CurrentUser.token())
                .flatMap(t -> service.write(t.getT1(), t.getT2(), r.productId(), r.sku(), r.rating(), r.title(),
                        r.content()))
                .map(ResponseData::success);
    }

    /** Chủ review sửa, chỉ khi còn PENDING. */
    @PutMapping("/{id}")
    public Mono<ResponseData<ReviewView>> update(@PathVariable String id, @Valid @RequestBody UpdateReviewRequest r) {
        return CurrentUser.require()
                .flatMap(user -> service.edit(id, user, r.rating(), r.title(), r.content()))
                .map(ResponseData::success);
    }

    /** Chủ review tự gỡ: status DELETED_BY_USER (không xóa thật). */
    @DeleteMapping("/{id}")
    public Mono<ResponseData<ReviewView>> delete(@PathVariable String id) {
        return CurrentUser.require()
                .flatMap(user -> service.withdraw(id, user))
                .map(ResponseData::success);
    }
}
