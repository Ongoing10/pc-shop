package com.pcshop.inventory.domain.reservation;

import java.time.LocalDateTime;

/**
 * Aggregate hàng đang giữ cho một đơn ở một kho (một bước của Saga đặt hàng). Một dòng đơn có thể chia nhiều kho.
 * HOLD → CONFIRMED (đơn bắt đầu giao, đã trừ kho) hoặc RELEASED (đơn hủy). EXPIRED dành cho hạn giữ hàng,
 * hiện chưa dùng: hạn thanh toán do ordering quản lý và hủy đơn qua order.cancelled.
 */
public final class StockReservation {

    public enum Status {
        HOLD(1), CONFIRMED(2), RELEASED(3), EXPIRED(4);

        private final int code;

        Status(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        public static Status of(int code) {
            for (Status s : values()) {
                if (s.code == code) {
                    return s;
                }
            }
            throw new IllegalArgumentException("Trạng thái giữ hàng không hợp lệ: " + code);
        }
    }

    private final Long id;
    private final String orderCode;
    private final String sku;
    private final Long warehouseId;
    private final int quantity;
    private Status status;
    private final LocalDateTime expiresAt;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private StockReservation(Long id, String orderCode, String sku, Long warehouseId, int quantity, Status status,
                             LocalDateTime expiresAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.orderCode = orderCode;
        this.sku = sku;
        this.warehouseId = warehouseId;
        this.quantity = quantity;
        this.status = status;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    static StockReservation hold(String orderCode, String sku, Long warehouseId, int quantity, LocalDateTime now) {
        return new StockReservation(null, orderCode, sku, warehouseId, quantity, Status.HOLD, null, now, now);
    }

    public static StockReservation restore(Long id, String orderCode, String sku, Long warehouseId, int quantity,
                                           Status status, LocalDateTime expiresAt, LocalDateTime createdAt,
                                           LocalDateTime updatedAt) {
        return new StockReservation(id, orderCode, sku, warehouseId, quantity, status, expiresAt, createdAt,
                updatedAt);
    }

    /** Đơn bắt đầu giao: hàng đã trừ khỏi kho. */
    public void confirm(LocalDateTime now) {
        close(Status.CONFIRMED, now);
    }

    /** Đơn hủy: hàng trả lại cho kho. */
    public void release(LocalDateTime now) {
        close(Status.RELEASED, now);
    }

    private void close(Status to, LocalDateTime now) {
        if (status != Status.HOLD) {
            throw new IllegalStateException("Giữ hàng " + id + " đã đóng (" + status + ")");
        }
        status = to;
        updatedAt = now;
    }

    public Long id() { return id; }
    public String orderCode() { return orderCode; }
    public String sku() { return sku; }
    public Long warehouseId() { return warehouseId; }
    public int quantity() { return quantity; }
    public Status status() { return status; }
    public LocalDateTime expiresAt() { return expiresAt; }
    public LocalDateTime createdAt() { return createdAt; }
    public LocalDateTime updatedAt() { return updatedAt; }
}
