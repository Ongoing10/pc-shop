package com.pcshop.inventory.application.port.out;

import com.pcshop.inventory.domain.warehouse.Warehouse;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate Warehouse. */
public interface WarehouseRepository {

    Optional<Warehouse> findById(Long id);

    List<Warehouse> findAllById(Collection<Long> ids);

    /** Kho đang hoạt động, theo mã. */
    List<Warehouse> listActive();

    boolean existsByCode(String code);

    Warehouse save(Warehouse warehouse);

    void flush();
}
