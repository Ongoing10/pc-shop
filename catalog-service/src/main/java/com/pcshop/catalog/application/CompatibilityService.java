package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.CompatibilityRuleRepository;
import com.pcshop.catalog.application.port.out.ProductRepository;
import com.pcshop.catalog.application.view.CatalogViews.RuleView;
import com.pcshop.catalog.domain.compatibility.CompatibilityChecker;
import com.pcshop.catalog.domain.compatibility.CompatibilityReport;
import com.pcshop.catalog.domain.compatibility.CompatibilityRule;
import com.pcshop.catalog.domain.compatibility.RuleDefinition;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Use case kiểm tra tương thích (nạp linh kiện + luật rồi giao cho {@link CompatibilityChecker}) và quản trị luật.
 */
@ApplicationScoped
public class CompatibilityService {

    @Inject
    ProductRepository products;

    @Inject
    CompatibilityRuleRepository rules;

    /**
     * @param skus danh sách SKU; một SKU xuất hiện nhiều lần = nhiều chiếc (vd 2 kit RAM), tính cả vào tổng công suất
     */
    public CompatibilityReport check(List<String> skus) {
        Map<String, Product> bySku = products.findBySkus(new LinkedHashSet<>(skus)).stream()
                .filter(Product::isActive)
                .collect(Collectors.toMap(Product::sku, Function.identity()));
        List<String> missing = skus.stream().filter(s -> !bySku.containsKey(s)).distinct().toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy sản phẩm đang bán: " + missing);
        }
        // cùng SKU → cùng instance, để engine nhận ra là nhiều chiếc của một linh kiện
        return CompatibilityChecker.evaluate(skus.stream().map(bySku::get).toList(), rules.listActive());
    }

    // ------------------------------------------------------------------ quản trị luật (product:write)

    public List<RuleView> listRules() {
        return rules.listAll().stream().map(RuleView::of).toList();
    }

    public RuleView rule(String code) {
        return RuleView.of(find(code));
    }

    public RuleView createRule(String code, RuleDefinition definition) {
        if (rules.findByCode(code).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã luật đã tồn tại: " + code);
        }
        return RuleView.of(rules.insert(CompatibilityRule.define(code, definition, Instant.now())));
    }

    public RuleView updateRule(String code, RuleDefinition definition) {
        CompatibilityRule rule = find(code);
        rule.redefine(definition, Instant.now());
        rules.update(rule);
        return RuleView.of(rule);
    }

    public RuleView setRuleActive(String code, boolean active) {
        CompatibilityRule rule = find(code);
        rule.setActive(active, Instant.now());
        rules.update(rule);
        return RuleView.of(rule);
    }

    public List<RuleView> setRulesActive(List<String> codes, boolean active) {
        BulkErrors errors = BulkErrors.check(codes);
        List<CompatibilityRule> found = rules.findByCodes(codes);
        errors.missing(codes, found.stream().map(CompatibilityRule::code).toList(), "Không tìm thấy").throwIfAny();
        Instant now = Instant.now();
        found.forEach(r -> {
            r.setActive(active, now);
            rules.update(r);
        });
        return found.stream().map(RuleView::of).toList();
    }

    private CompatibilityRule find(String code) {
        return rules.findByCode(code).orElseThrow(() -> BusinessException.notFound("luật tương thích", code));
    }
}
