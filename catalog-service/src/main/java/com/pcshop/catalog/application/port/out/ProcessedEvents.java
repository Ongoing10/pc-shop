package com.pcshop.catalog.application.port.out;

import java.util.UUID;

/** Idempotent consumer: đánh dấu event Kafka đã xử lý. */
public interface ProcessedEvents {

    /** false nếu event đã được xử lý trước đó (Kafka giao lại). */
    boolean markProcessed(UUID eventId);
}
