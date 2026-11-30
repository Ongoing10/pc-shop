package com.pcshop.inventory.application.port.out;

import java.util.UUID;

/**
 * Phía inventory của Saga: idempotent consumer + trả lời ordering. Adapter ghi outbox (integration event
 * stock.reserved / stock.reserve-failed) trong CÙNG transaction của việc giữ hàng.
 */
public interface SagaMessaging {

    boolean alreadyProcessed(UUID eventId);

    void markProcessed(UUID eventId);

    void stockReserved(String orderCode);

    void stockReserveFailed(String orderCode, String sku, String reason);
}
