package com.pcshop.catalog.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.catalog.application.SalesFeedbackService;
import com.pcshop.events.Events;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

/** Điểm sao từ review-service (review.stats-changed): ghi đè bằng số tổng mới nhất. */
@ApplicationScoped
public class RatingConsumer {

    @Inject
    SalesFeedbackService feedback;

    @Inject
    ObjectMapper mapper;

    @Incoming("review-stats-changed")
    @Blocking
    public void onStatsChanged(String json) throws JsonProcessingException {
        Events.ReviewStatsChanged event = mapper.readValue(json, Events.ReviewStatsChanged.class);
        feedback.applyRating(event.productId(), event.average(), event.count(), event.computedAt());
    }
}
