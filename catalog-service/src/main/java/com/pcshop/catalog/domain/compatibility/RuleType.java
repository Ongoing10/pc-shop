package com.pcshop.catalog.domain.compatibility;

import com.pcshop.kernel.DomainException;

import java.util.Arrays;

/**
 * Kiểu luật của rule engine (xem {@link CompatibilityChecker}).
 * <ul>
 *   <li>EQUALS: giá trị nguồn bằng giá trị đích; một bên là mảng thì chỉ cần có phần tử chung</li>
 *   <li>IN: giá trị nguồn nằm trong mảng ở đích</li>
 *   <li>LTE: số ở nguồn ≤ số ở đích</li>
 *   <li>SUM_TDP_LTE_WATTAGE: tổng source_field mọi linh kiện × margin ≤ target_field của nguồn điện</li>
 *   <li>SUM_LTE: tổng source_field của nhóm nguồn ≤ target_field của từng linh kiện đích</li>
 *   <li>MAX_COUNT: số linh kiện thuộc source_category ≤ max_count</li>
 * </ul>
 */
public enum RuleType {
    EQUALS, IN, LTE, SUM_TDP_LTE_WATTAGE, SUM_LTE, MAX_COUNT;

    public static RuleType parse(String value) {
        try {
            return valueOf(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw DomainException.rule("rule_type phải là một trong " + Arrays.toString(values()));
        }
    }
}
