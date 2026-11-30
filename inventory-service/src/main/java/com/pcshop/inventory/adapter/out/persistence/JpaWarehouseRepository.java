package com.pcshop.inventory.adapter.out.persistence;

import com.pcshop.inventory.application.port.out.WarehouseRepository;
import com.pcshop.inventory.domain.warehouse.Warehouse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Aggregate Warehouse trên bảng warehouses. */
@ApplicationScoped
public class JpaWarehouseRepository implements WarehouseRepository {

    @Inject
    WarehouseEntityRepository rows;

    @Override
    public Optional<Warehouse> findById(Long id) {
        return rows.findByIdOptional(id).map(JpaWarehouseRepository::toDomain);
    }

    @Override
    public List<Warehouse> findAllById(Collection<Long> ids) {
        return rows.list("id in ?1", ids).stream().map(JpaWarehouseRepository::toDomain).toList();
    }

    @Override
    public List<Warehouse> listActive() {
        return rows.listActive().stream().map(JpaWarehouseRepository::toDomain).toList();
    }

    @Override
    public boolean existsByCode(String code) {
        return rows.existsByCode(code);
    }

    @Override
    public Warehouse save(Warehouse w) {
        WarehouseEntity e = w.id() == null ? new WarehouseEntity() : rows.findById(w.id());
        e.code = w.code();
        e.name = w.name();
        e.address = w.address();
        e.isActive = w.isActive() ? 1 : 0;
        if (w.id() == null) {
            rows.persist(e);
        }
        return toDomain(e);
    }

    @Override
    public void flush() {
        rows.flush();
    }

    static Warehouse toDomain(WarehouseEntity e) {
        return Warehouse.restore(e.id, e.code, e.name, e.address, e.isActive == 1);
    }
}
