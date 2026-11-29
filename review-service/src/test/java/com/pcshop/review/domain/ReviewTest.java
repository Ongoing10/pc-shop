package com.pcshop.review.domain;

import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quy tắc review và thống kê sao, kiểm tra thẳng trên domain. */
class ReviewTest {

    private static final UUID AUTHOR = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-26T03:00:00Z");

    private static Review review(ReviewStatus status) {
        return Review.restore("r1", "p1", "CPU-1", AUTHOR, "A", null, 4, "t", "c", false, status, 0, null, NOW, NOW);
    }

    @Test
    void verifiedPurchaseWhenOrderKnown() {
        assertThat(Review.write("p1", "CPU-1", AUTHOR, "A", "DH1", 5, null, null, NOW).verifiedPurchase()).isTrue();
        assertThat(Review.write("p1", "CPU-1", AUTHOR, "A", null, 5, null, null, NOW).verifiedPurchase()).isFalse();
        assertThatThrownBy(() -> Review.write("p1", "CPU-1", AUTHOR, "A", null, 6, null, null, NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void onlyAuthorEditsAndOnlyWhilePending() {
        assertThatThrownBy(() -> review(ReviewStatus.PENDING).edit(UUID.randomUUID(), 3, null, null, NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> review(ReviewStatus.APPROVED).edit(AUTHOR, 3, null, null, NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void moderationFollowsAllowedFlow() {
        Review r = review(ReviewStatus.REJECTED);
        r.moderate(ReviewStatus.APPROVED, NOW);
        assertThat(r.status()).isEqualTo(ReviewStatus.APPROVED);
        assertThatThrownBy(() -> review(ReviewStatus.DELETED_BY_USER).checkModeration(ReviewStatus.APPROVED))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> review(ReviewStatus.REJECTED).checkModeration(ReviewStatus.REJECTED))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void withdrawingApprovedReviewChangesStats() {
        assertThat(review(ReviewStatus.APPROVED).withdraw(AUTHOR, NOW)).isTrue();
        assertThat(review(ReviewStatus.PENDING).withdraw(AUTHOR, NOW)).isFalse();
        assertThatThrownBy(() -> review(ReviewStatus.DELETED_BY_USER).reply(UUID.randomUUID(), "x", NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void summaryRoundsAverageAndFillsAllStars() {
        RatingSummary s = RatingSummary.of(Map.of(5, 2L, 4, 1L));
        assertThat(s.average()).isEqualTo(4.67);
        assertThat(s.count()).isEqualTo(3);
        assertThat(s.distribution()).containsEntry(1, 0L).containsEntry(5, 2L).hasSize(5);
    }
}
