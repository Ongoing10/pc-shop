package com.pcshop.review.adapter.out.persistence;

import com.pcshop.contracts.PageResponse;
import com.pcshop.review.application.ReviewView;
import com.pcshop.review.application.port.out.ReviewPorts.ReviewQueries;
import com.pcshop.review.application.port.out.ReviewPorts.ReviewRepository;
import com.pcshop.review.domain.Review;
import com.pcshop.review.domain.ReviewStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** Aggregate Review trên collection reviews, kèm read model (lọc, phân trang, gom nhóm theo sao). */
@Component
class MongoReviewAdapter implements ReviewRepository, ReviewQueries {

    private final ReviewDocumentRepository reviews;
    private final ReactiveMongoTemplate mongo;

    MongoReviewAdapter(ReviewDocumentRepository reviews, ReactiveMongoTemplate mongo) {
        this.reviews = reviews;
        this.mongo = mongo;
    }

    @Override
    public Mono<Review> findById(String id) {
        return reviews.findById(id).map(MongoReviewAdapter::toDomain);
    }

    @Override
    public Flux<Review> findAllById(Collection<String> ids) {
        return reviews.findAllById(ids).map(MongoReviewAdapter::toDomain);
    }

    @Override
    public Mono<Review> save(Review r) {
        return reviews.save(toDocument(r)).map(MongoReviewAdapter::toDomain);
    }

    @Override
    public Mono<PageResponse<ReviewView>> approved(String productId, String sku, int page, int size) {
        return page(productCriteria(productId, sku).and("status").is(ReviewStatus.APPROVED.code()), page, size);
    }

    @Override
    public Mono<PageResponse<ReviewView>> adminSearch(Integer status, String productId, int page, int size) {
        Criteria criteria = new Criteria();
        if (status != null) {
            criteria = criteria.and("status").is(status);
        }
        if (productId != null && !productId.isBlank()) {
            criteria = criteria.and("product_id").is(productId);
        }
        return page(criteria, page, size);
    }

    @Override
    public Mono<Map<Integer, Long>> approvedCountByStar(String productId, String sku) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(productCriteria(productId, sku).and("status").is(ReviewStatus.APPROVED.code())),
                Aggregation.group("rating").count().as("count"));
        return mongo.aggregate(agg, "reviews", org.bson.Document.class)
                .collectMap(row -> ((Number) row.get("_id")).intValue(), row -> ((Number) row.get("count")).longValue(),
                        LinkedHashMap::new);
    }

    // ------------------------------------------------------------------

    private Mono<PageResponse<ReviewView>> page(Criteria criteria, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        Query query = new Query(criteria).with(Sort.by(Sort.Direction.DESC, "created_at"))
                .skip((long) safePage * safeSize).limit(safeSize);
        return Mono.zip(mongo.find(query, ReviewDocument.class).map(d -> ReviewView.of(toDomain(d))).collectList(),
                        mongo.count(new Query(criteria), ReviewDocument.class))
                .map(t -> PageResponse.of(t.getT1(), safePage, safeSize, t.getT2()));
    }

    /** Theo productId (ObjectId của catalog) nếu có, không thì theo sku. */
    private static Criteria productCriteria(String productId, String sku) {
        return productId != null && !productId.isBlank()
                ? Criteria.where("product_id").is(productId)
                : Criteria.where("sku").is(sku);
    }

    static Review toDomain(ReviewDocument d) {
        ReviewDocument.AdminReply reply = d.getAdminReply();
        return Review.restore(d.getId(), d.getProductId(), d.getSku(), d.getUserId(), d.getUserDisplayName(),
                d.getOrderCode(), d.getRating(), d.getTitle(), d.getContent(), d.isVerifiedPurchase(),
                ReviewStatus.of(d.getStatus()), d.getHelpfulCount(),
                reply == null ? null : new Review.AdminReply(reply.getContent(), reply.getRepliedBy(), reply.getRepliedAt()),
                d.getCreatedAt(), d.getUpdatedAt());
    }

    static ReviewDocument toDocument(Review r) {
        ReviewDocument d = new ReviewDocument();
        d.setId(r.id());
        d.setProductId(r.productId());
        d.setSku(r.sku());
        d.setUserId(r.userId());
        d.setUserDisplayName(r.userDisplayName());
        d.setOrderCode(r.orderCode());
        d.setRating(r.rating());
        d.setTitle(r.title());
        d.setContent(r.content());
        d.setVerifiedPurchase(r.verifiedPurchase());
        d.setStatus(r.status().code());
        d.setHelpfulCount(r.helpfulCount());
        if (r.adminReply() != null) {
            ReviewDocument.AdminReply reply = new ReviewDocument.AdminReply();
            reply.setContent(r.adminReply().content());
            reply.setRepliedBy(r.adminReply().repliedBy());
            reply.setRepliedAt(r.adminReply().repliedAt());
            d.setAdminReply(reply);
        }
        d.setCreatedAt(r.createdAt());
        d.setUpdatedAt(r.updatedAt());
        return d;
    }
}
