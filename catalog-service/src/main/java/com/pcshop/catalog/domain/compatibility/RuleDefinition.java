package com.pcshop.catalog.domain.compatibility;

import com.pcshop.kernel.DomainException;

/**
 * Nội dung một luật tương thích (value object, tự kiểm tra khi tạo). MAX_COUNT chỉ cần sourceCategory + maxCount
 * (các trường đích bị bỏ); kiểu khác bắt buộc targetCategory, sourceField, targetField.
 *
 * @param sourceCategory danh mục nguồn; "*" = mọi linh kiện (dùng cho tổng công suất)
 * @param margin         hệ số an toàn, vd 1.2
 * @param severity       {@link CompatibilityRule#ERROR} (không lắp được) hoặc {@link CompatibilityRule#WARNING}
 * @param messageTemplate có thể dùng {source}, {target}, {sv}, {tv}
 */
public record RuleDefinition(String name, String sourceCategory, String targetCategory, RuleType ruleType,
                             String sourceField, String targetField, Double margin, Integer maxCount,
                             Integer severity, String messageTemplate) {

    public RuleDefinition {
        boolean countOnly = ruleType == RuleType.MAX_COUNT;
        if (countOnly && maxCount == null) {
            throw DomainException.rule("Luật MAX_COUNT cần maxCount");
        }
        if (!countOnly && (blank(targetCategory) || blank(sourceField) || blank(targetField))) {
            throw DomainException.rule("Luật " + ruleType + " cần targetCategory, sourceField và targetField");
        }
        if (countOnly) {
            targetCategory = null;
            sourceField = null;
            targetField = null;
        } else {
            maxCount = null;
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
