package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.compatibility.CompatibilityRule;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate CompatibilityRule. */
public interface CompatibilityRuleRepository {

    Optional<CompatibilityRule> findByCode(String code);

    List<CompatibilityRule> findByCodes(Collection<String> codes);

    /** Theo mã. */
    List<CompatibilityRule> listAll();

    List<CompatibilityRule> listActive();

    CompatibilityRule insert(CompatibilityRule rule);

    void update(CompatibilityRule rule);
}
