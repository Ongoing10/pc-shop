package com.pcshop.review.adapter.out.persistence;

import org.springframework.data.mongodb.repository.ReactiveMongoRepository;

/** Truy vấn có lọc/phân trang nằm ở MongoReviewAdapter (ReactiveMongoTemplate). */
interface ReviewDocumentRepository extends ReactiveMongoRepository<ReviewDocument, String> {
}
