package com.pcshop.inventory.application.port.out;

import com.pcshop.inventory.domain.stock.StockMovement;

/** Sổ biến động kho: chỉ thêm. */
public interface MovementRepository {

    void append(StockMovement movement);
}
