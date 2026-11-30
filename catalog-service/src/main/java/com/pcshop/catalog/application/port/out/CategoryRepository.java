package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.category.Category;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate Category. */
public interface CategoryRepository {

    Optional<Category> findByCode(String code);

    Optional<Category> findActiveByCode(String code);

    List<Category> findByCodes(Collection<String> codes);

    /** Theo sort_order. */
    List<Category> listAll();

    List<Category> listActive();

    boolean existsBySlugExcept(String slug, String exceptCode);

    Category insert(Category category);

    void update(Category category);
}
