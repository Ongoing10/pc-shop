package com.pcshop.review.application;

import com.pcshop.review.domain.Review;

import java.time.Instant;
import java.util.UUID;

/** Review trả cho client (JSON giữ đúng tên trường như trước khi chuyển DDD). status: 1–4, xem ReviewStatus. */
public record ReviewView(String id, String productId, String sku, UUID userId, String userDisplayName,
                         String orderCode, int rating, String title, String content, boolean verifiedPurchase,
                         int status, int helpfulCount, Review.AdminReply adminReply, Instant createdAt,
                         Instant updatedAt) {

    public static ReviewView of(Review r) {
        return new ReviewView(r.id(), r.productId(), r.sku(), r.userId(), r.userDisplayName(), r.orderCode(),
                r.rating(), r.title(), r.content(), r.verifiedPurchase(), r.status().code(), r.helpfulCount(),
                r.adminReply(), r.createdAt(), r.updatedAt());
    }
}
