package com.pcshop.review.domain;

import com.pcshop.kernel.DomainException;

import java.time.Instant;
import java.util.UUID;

/**
 * Aggregate đánh giá sản phẩm. Quy tắc: điểm 1–5; người viết chỉ sửa khi còn chờ duyệt (đã duyệt thì sửa sẽ lách qua
 * kiểm duyệt), tự gỡ = DELETED_BY_USER (không xóa thật); nhân viên duyệt / từ chối theo luồng của
 * {@link ReviewStatus}; không trả lời review đã bị gỡ. {@code id} null khi chưa lưu.
 */
public final class Review {

    /** Phản hồi của cửa hàng dưới review (value object). */
    public record AdminReply(String content, UUID repliedBy, Instant repliedAt) {
    }

    private final String id;
    private final String productId;
    private final String sku;
    private final UUID userId;
    private final String userDisplayName;
    private final String orderCode;
    private int rating;
    private String title;
    private String content;
    private final boolean verifiedPurchase;
    private ReviewStatus status;
    private final int helpfulCount;
    private AdminReply adminReply;
    private final Instant createdAt;
    private Instant updatedAt;

    private Review(String id, String productId, String sku, UUID userId, String userDisplayName, String orderCode,
                   int rating, String title, String content, boolean verifiedPurchase, ReviewStatus status,
                   int helpfulCount, AdminReply adminReply, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.productId = productId;
        this.sku = sku;
        this.userId = userId;
        this.userDisplayName = userDisplayName;
        this.orderCode = orderCode;
        this.rating = checkRating(rating);
        this.title = title;
        this.content = content;
        this.verifiedPurchase = verifiedPurchase;
        this.status = status;
        this.helpfulCount = helpfulCount;
        this.adminReply = adminReply;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Review mới, chờ duyệt.
     *
     * @param orderCode đơn HOÀN TẤT chứa sản phẩm (null = chưa mua: review không có nhãn "đã mua hàng")
     */
    public static Review write(String productId, String sku, UUID userId, String displayName, String orderCode,
                               int rating, String title, String content, Instant now) {
        return new Review(null, productId, sku, userId, displayName, orderCode, rating, title, content,
                orderCode != null, ReviewStatus.PENDING, 0, null, now, now);
    }

    public static Review restore(String id, String productId, String sku, UUID userId, String userDisplayName,
                                 String orderCode, int rating, String title, String content,
                                 boolean verifiedPurchase, ReviewStatus status, int helpfulCount,
                                 AdminReply adminReply, Instant createdAt, Instant updatedAt) {
        return new Review(id, productId, sku, userId, userDisplayName, orderCode, rating, title, content,
                verifiedPurchase, status, helpfulCount, adminReply, createdAt, updatedAt);
    }

    public void edit(UUID actor, int rating, String title, String content, Instant now) {
        requireAuthor(actor);
        if (status != ReviewStatus.PENDING) {
            throw DomainException.rule("Chỉ sửa được review đang chờ duyệt");
        }
        this.rating = checkRating(rating);
        this.title = title;
        this.content = content;
        updatedAt = now;
    }

    /** @return true nếu review đang hiện công khai (thống kê sao của sản phẩm đổi) */
    public boolean withdraw(UUID actor, Instant now) {
        requireAuthor(actor);
        if (status == ReviewStatus.DELETED_BY_USER) {
            return false;
        }
        boolean wasApproved = status == ReviewStatus.APPROVED;
        status = ReviewStatus.DELETED_BY_USER;
        updatedAt = now;
        return wasApproved;
    }

    /** Kiểm tra trước (API hàng loạt gom lỗi từng review rồi mới đổi). */
    public void checkModeration(ReviewStatus to) {
        boolean allowed = switch (to) {
            case APPROVED -> ReviewStatus.APPROVE_FROM.contains(status);
            case REJECTED -> ReviewStatus.REJECT_FROM.contains(status);
            default -> false;
        };
        if (!allowed) {
            throw DomainException.rule("Không thể chuyển review từ trạng thái " + status.code() + " sang " + to.code());
        }
    }

    /** Nhân viên duyệt / từ chối. */
    public void moderate(ReviewStatus to, Instant now) {
        checkModeration(to);
        status = to;
        updatedAt = now;
    }

    /** Trả lời dưới review (ghi đè câu trả lời cũ nếu có). */
    public void reply(UUID staff, String content, Instant now) {
        if (status == ReviewStatus.DELETED_BY_USER) {
            throw DomainException.rule("Review đã bị người viết gỡ");
        }
        adminReply = new AdminReply(content, staff, now);
        updatedAt = now;
    }

    /** Đã duyệt thì ai cũng xem được; còn lại chỉ người viết hoặc nhân viên. {@code viewer} null = khách. */
    public boolean isVisibleTo(UUID viewer, boolean staff) {
        return status == ReviewStatus.APPROVED || staff || (viewer != null && viewer.equals(userId));
    }

    private void requireAuthor(UUID actor) {
        if (!userId.equals(actor)) {
            throw DomainException.forbidden("Đây không phải review của bạn");
        }
    }

    private static int checkRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw DomainException.rule("Điểm đánh giá phải từ 1 đến 5");
        }
        return rating;
    }

    public String id() { return id; }
    public String productId() { return productId; }
    public String sku() { return sku; }
    public UUID userId() { return userId; }
    public String userDisplayName() { return userDisplayName; }
    public String orderCode() { return orderCode; }
    public int rating() { return rating; }
    public String title() { return title; }
    public String content() { return content; }
    public boolean verifiedPurchase() { return verifiedPurchase; }
    public ReviewStatus status() { return status; }
    public int helpfulCount() { return helpfulCount; }
    public AdminReply adminReply() { return adminReply; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
