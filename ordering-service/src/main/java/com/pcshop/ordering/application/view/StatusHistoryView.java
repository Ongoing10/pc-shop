package com.pcshop.ordering.application.view;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một dòng timeline của đơn. fromStatus null = lúc tạo đơn; createdBy null = hệ thống. */
public record StatusHistoryView(Long id, Long orderId, Integer fromStatus, Integer toStatus, String reason,
                                UUID createdBy, LocalDateTime createdAt) {
}
