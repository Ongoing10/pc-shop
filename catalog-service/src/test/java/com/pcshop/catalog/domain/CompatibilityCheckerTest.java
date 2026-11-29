package com.pcshop.catalog.domain;

import com.pcshop.catalog.domain.compatibility.CompatibilityChecker;
import com.pcshop.catalog.domain.compatibility.CompatibilityRule;
import com.pcshop.catalog.domain.compatibility.RuleDefinition;
import com.pcshop.catalog.domain.compatibility.RuleType;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.catalog.domain.product.ProductDetails;
import com.pcshop.catalog.domain.product.ProductStatus;
import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rule engine thuần (domain service CompatibilityChecker), không cần Mongo. Luật giống seed trong changelog. */
class CompatibilityCheckerTest {

    private static final String TEMPLATE = "{source} / {target}: {sv} vs {tv}";

    private static Product part(String category, String name, Map<String, Object> compat) {
        ProductDetails details = new ProductDetails(name, name, category, null, null, null, null, null, Map.of(),
                compat, null, null);
        return Product.restore("id-" + name, name, details, BigDecimal.TEN, ProductStatus.ACTIVE, null, 0, 0, null,
                null, null, null);
    }

    private static CompatibilityRule rule(String code, RuleType type, String source, String target,
                                          String sourceField, String targetField, Double margin, int severity) {
        return CompatibilityRule.define(code, new RuleDefinition(code, source, target, type, sourceField, targetField,
                margin, null, severity, TEMPLATE), null);
    }

    private static CompatibilityRule rule(String code, RuleType type, String source, String target,
                                          String sourceField, String targetField) {
        return rule(code, type, source, target, sourceField, targetField, null, CompatibilityRule.ERROR);
    }

    private static CompatibilityRule maxCount(String code, String category, int max, int severity) {
        return CompatibilityRule.define(code, new RuleDefinition(code, category, null, RuleType.MAX_COUNT, null, null,
                null, max, severity, TEMPLATE), null);
    }

    private static final Product CPU_INTEL = part("CPU", "i5", Map.of("socket", "LGA1700", "memory_types",
            List.of("DDR4", "DDR5"), "tdp_w", 125));
    private static final Product MB_AM5 = part("MAINBOARD", "B650", Map.of("socket", "AM5", "memory_type", "DDR5",
            "ram_slots", 2));
    private static final Product MB_LGA = part("MAINBOARD", "B760", Map.of("socket", "LGA1700", "memory_type", "DDR5",
            "ram_slots", 4));
    private static final Product RAM_KIT = part("RAM", "kit", Map.of("memory_type", "DDR5", "modules", 2));
    private static final Product PSU_500 = part("PSU", "psu500", Map.of("wattage", 500));
    private static final Product GPU = part("GPU", "4070", Map.of("tdp_w", 320));

    @Test
    void socketMismatchIsError() {
        var result = CompatibilityChecker.evaluate(List.of(CPU_INTEL, MB_AM5),
                List.of(rule("CPU_MB_SOCKET", RuleType.EQUALS, "CPU", "MAINBOARD", "socket", "socket")));
        assertFalse(result.compatible());
        assertEquals("CPU_MB_SOCKET", result.issues().get(0).ruleCode());
    }

    @Test
    void matchingBuildIsCompatible() {
        var result = CompatibilityChecker.evaluate(List.of(CPU_INTEL, MB_LGA, RAM_KIT),
                List.of(rule("CPU_MB_SOCKET", RuleType.EQUALS, "CPU", "MAINBOARD", "socket", "socket"),
                        rule("RAM_MB_SLOTS", RuleType.SUM_LTE, "RAM", "MAINBOARD", "modules", "ram_slots"),
                        maxCount("ONE_CPU", "CPU", 1, CompatibilityRule.ERROR)));
        assertTrue(result.compatible());
        assertTrue(result.issues().isEmpty());
        // không có luật công suất: số cần = tổng TDP
        assertEquals(result.estimatedWattage(), result.requiredWattage());
    }

    @Test
    void ramModulesExceedingSlotsIsError() {
        // 2 kit x 2 thanh = 4 thanh, mainboard chỉ có 2 khe
        var result = CompatibilityChecker.evaluate(List.of(MB_AM5, RAM_KIT, RAM_KIT),
                List.of(rule("RAM_MB_SLOTS", RuleType.SUM_LTE, "RAM", "MAINBOARD", "modules", "ram_slots")));
        assertFalse(result.compatible());
        assertEquals("RAM / B650: 4 vs 2", result.issues().get(0).message());
    }

    @Test
    void twoCpusExceedMaxCount() {
        var result = CompatibilityChecker.evaluate(List.of(CPU_INTEL, CPU_INTEL, MB_LGA),
                List.of(maxCount("ONE_CPU", "CPU", 1, CompatibilityRule.ERROR)));
        assertFalse(result.compatible());
        assertEquals("ONE_CPU", result.issues().get(0).ruleCode());
    }

    @Test
    void wattageUsesMarginAndCountsEveryPart() {
        CompatibilityRule psu = rule("PSU_WATTAGE", RuleType.SUM_TDP_LTE_WATTAGE, "*", "PSU", "tdp_w", "wattage", 1.2,
                CompatibilityRule.ERROR);
        // (125 + 320) x 1.2 = 534 > 500
        var result = CompatibilityChecker.evaluate(List.of(CPU_INTEL, GPU, PSU_500), List.of(psu));
        assertFalse(result.compatible());
        assertEquals(445, result.estimatedWattage());
        assertEquals(534, result.requiredWattage());
    }

    @Test
    void missingSpecSkipsRule() {
        Product unknownCase = part("CASE", "case", Map.of());
        var result = CompatibilityChecker.evaluate(List.of(GPU, unknownCase),
                List.of(rule("GPU_CASE_LENGTH", RuleType.LTE, "GPU", "CASE", "length_mm", "max_gpu_length_mm")));
        assertTrue(result.compatible());
    }

    @Test
    void warningDoesNotBreakCompatibility() {
        CompatibilityRule coolers = maxCount("ONE_COOLER", "COOLER", 1, CompatibilityRule.WARNING);
        Product cooler = part("COOLER", "cooler", Map.of());
        var result = CompatibilityChecker.evaluate(List.of(cooler, cooler), List.of(coolers));
        assertTrue(result.compatible());
        assertEquals(1, result.issues().size());
    }

    @Test
    void ruleDefinitionRequiresFieldsForPairRules() {
        assertThrows(DomainException.class, () -> new RuleDefinition("x", "CPU", null, RuleType.EQUALS, "socket",
                "socket", null, null, 1, TEMPLATE));
        assertThrows(DomainException.class, () -> new RuleDefinition("x", "CPU", null, RuleType.MAX_COUNT, null, null,
                null, null, 1, TEMPLATE));
    }

    @Test
    void publishedProductCannotReturnToDraft() {
        Product active = part("CPU", "i7", Map.of());
        assertThrows(DomainException.class, () -> active.checkStatusChange(ProductStatus.DRAFT));
        assertTrue(active.changeStatus(ProductStatus.HIDDEN, "admin", null));
        assertFalse(active.changeStatus(ProductStatus.ACTIVE, "admin", null));
    }
}
