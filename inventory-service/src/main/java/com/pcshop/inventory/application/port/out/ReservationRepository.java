package com.pcshop.inventory.application.port.out;

import com.pcshop.inventory.domain.reservation.StockReservation;

import java.util.List;

/** Lưu / nạp aggregate StockReservation. */
public interface ReservationRepository {

    boolean existsForOrder(String orderCode);

    /** Các phần hàng đang giữ (HOLD) của đơn, theo thứ tự tạo. */
    List<StockReservation> findHeld(String orderCode);

    void save(StockReservation reservation);
}
