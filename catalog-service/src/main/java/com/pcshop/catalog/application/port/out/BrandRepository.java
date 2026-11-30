package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.category.Brand;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate Brand. */
public interface BrandRepository {

    Optional<Brand> findByCode(String code);

    Optional<Brand> findActiveByCode(String code);

    List<Brand> findByCodes(Collection<String> codes);

    /** Theo tên. */
    List<Brand> listAll();

    List<Brand> listActive();

    boolean existsBySlugExcept(String slug, String exceptCode);

    Brand insert(Brand brand);

    void update(Brand brand);
}
