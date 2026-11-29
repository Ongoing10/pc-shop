package com.pcshop.catalog.domain.compatibility;

import java.util.List;

/**
 * Kết quả của rule engine (trả thẳng cho client và PC Builder).
 *
 * @param estimatedWattage tổng TDP các linh kiện (chưa nhân hệ số)
 * @param requiredWattage  công suất nguồn tối thiểu = estimatedWattage × margin của luật SUM_TDP_LTE_WATTAGE đang bật
 *                         (không có luật đó thì bằng estimatedWattage)
 */
public record CompatibilityReport(boolean compatible, List<Issue> issues, int estimatedWattage, int requiredWattage) {

    public record Issue(String ruleCode, int severity, String message) {
    }
}
