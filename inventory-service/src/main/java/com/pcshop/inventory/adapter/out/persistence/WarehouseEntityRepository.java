package com.pcshop.inventory.adapter.out.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class WarehouseEntityRepository implements PanacheRepository<WarehouseEntity> {

    public List<WarehouseEntity> listAllByCode() {
        return listAll(Sort.ascending("code"));
    }

    public boolean existsByCode(String code) {
        return count("code", code) > 0;
    }

    public List<WarehouseEntity> listActive() {
        return list("isActive", Sort.ascending("code"), 1);
    }
}
