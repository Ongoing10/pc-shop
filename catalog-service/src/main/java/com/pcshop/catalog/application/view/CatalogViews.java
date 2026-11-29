package com.pcshop.catalog.application.view;

import com.pcshop.catalog.domain.build.PcBuild;
import com.pcshop.catalog.domain.category.Brand;
import com.pcshop.catalog.domain.category.Category;
import com.pcshop.catalog.domain.category.SpecField;
import com.pcshop.catalog.domain.compatibility.CompatibilityRule;
import com.pcshop.catalog.domain.compatibility.RuleDefinition;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** View trả cho client của danh mục, thương hiệu, luật tương thích, cấu hình PC (tên trường như JSON cũ). */
public final class CatalogViews {

    private CatalogViews() {
    }

    /** isActive: 1 bật, 0 tắt. */
    public record CategoryView(String id, String code, String name, String slug, String pcSlot, Integer sortOrder,
                               Integer isActive, List<SpecField> specSchema, String createdBy, Instant createdAt,
                               String updatedBy, Instant updatedAt) {

        public static CategoryView of(Category c) {
            return new CategoryView(c.id(), c.code(), c.name(), c.slug(), c.pcSlot(), c.sortOrder(),
                    c.isActive() ? 1 : 0, c.specSchema(), c.createdBy(), c.createdAt(), c.updatedBy(), c.updatedAt());
        }
    }

    public record BrandView(String id, String code, String name, String slug, String logoUrl, Integer isActive,
                            Instant createdAt, Instant updatedAt) {

        public static BrandView of(Brand b) {
            return new BrandView(b.id(), b.code(), b.name(), b.slug(), b.logoUrl(), b.isActive() ? 1 : 0,
                    b.createdAt(), b.updatedAt());
        }
    }

    /** severity: 1 lỗi (không lắp được), 2 cảnh báo. */
    public record RuleView(String id, String code, String name, String sourceCategory, String targetCategory,
                           String ruleType, String sourceField, String targetField, Double margin, Integer maxCount,
                           Integer severity, String messageTemplate, Integer isActive, Instant createdAt,
                           Instant updatedAt) {

        public static RuleView of(CompatibilityRule r) {
            RuleDefinition d = r.definition();
            return new RuleView(r.id(), r.code(), d.name(), d.sourceCategory(), d.targetCategory(),
                    d.ruleType().name(), d.sourceField(), d.targetField(), d.margin(), d.maxCount(), d.severity(),
                    d.messageTemplate(), r.isActive() ? 1 : 0, r.createdAt(), r.updatedAt());
        }
    }

    public record PcBuildView(String id, String code, String userId, String name, String purpose, BigDecimal budget,
                              List<PcBuild.Item> items, BigDecimal totalPrice, Integer estimatedWattage,
                              Integer requiredWattage, PcBuild.Compatibility compatibilityResult,
                              Boolean isAiGenerated, Boolean isPublic, Instant createdAt, Instant updatedAt) {

        public static PcBuildView of(PcBuild b) {
            return new PcBuildView(b.id(), b.code(), b.userId(), b.name(), b.purpose(), b.budget(), b.items(),
                    b.totalPrice(), b.estimatedWattage(), b.requiredWattage(), b.compatibility(), b.aiGenerated(),
                    b.isPublic(), b.createdAt(), b.updatedAt());
        }
    }
}
