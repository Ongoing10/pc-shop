package com.pcshop.catalog.domain.compatibility;

import com.pcshop.catalog.domain.compatibility.CompatibilityReport.Issue;
import com.pcshop.catalog.domain.product.Product;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Domain service: rule engine tương thích TẤT ĐỊNH, chỉ dựa vào luật + thông số chuẩn hóa (compat) của linh kiện,
 * không dùng LLM. Cùng một danh sách linh kiện luôn cho cùng một kết quả; LLM (ai-service) chỉ diễn giải kết quả này.
 * Kiểu luật: xem {@link RuleType}. Linh kiện thiếu thông số mà luật cần thì bỏ qua luật đó (không đủ dữ liệu để kết luận).
 */
public final class CompatibilityChecker {

    private CompatibilityChecker() {
    }

    /**
     * @param parts linh kiện của cấu hình; một sản phẩm xuất hiện nhiều lần = nhiều chiếc (vd 2 kit RAM)
     * @param rules các luật đang bật
     */
    public static CompatibilityReport evaluate(List<Product> parts, List<CompatibilityRule> rules) {
        List<Issue> issues = new ArrayList<>();
        int estimatedWattage = sumNumber(parts, "tdp_w");
        int requiredWattage = estimatedWattage;
        for (CompatibilityRule rule : rules) {
            switch (rule.ruleType()) {
                case EQUALS, IN, LTE -> checkPairs(rule, parts, issues);
                case SUM_TDP_LTE_WATTAGE -> {
                    requiredWattage = (int) required(rule, parts);
                    checkWattage(rule, parts, issues);
                }
                case SUM_LTE -> checkSum(rule, parts, issues);
                case MAX_COUNT -> checkCount(rule, parts, issues);
            }
        }
        boolean compatible = issues.stream().noneMatch(i -> i.severity() == CompatibilityRule.ERROR);
        return new CompatibilityReport(compatible, issues, estimatedWattage, requiredWattage);
    }

    private static void checkPairs(CompatibilityRule rule, List<Product> parts, List<Issue> issues) {
        RuleDefinition d = rule.definition();
        List<Product> sources = distinct(inCategory(parts, d.sourceCategory()));
        List<Product> targets = distinct(inCategory(parts, d.targetCategory()));
        for (Product source : sources) {
            for (Product target : targets) {
                if (source == target) {
                    continue;
                }
                Object sv = source.compatValue(d.sourceField());
                Object tv = target.compatValue(d.targetField());
                if (sv == null || tv == null) {
                    continue;
                }
                boolean ok = switch (rule.ruleType()) {
                    case EQUALS -> overlaps(sv, tv);
                    case IN -> tv instanceof Collection<?> list
                            ? list.stream().anyMatch(v -> Objects.equals(str(v), str(sv)))
                            : Objects.equals(str(sv), str(tv));
                    default -> lte(sv, tv);
                };
                if (!ok) {
                    issues.add(new Issue(rule.code(), rule.severity(),
                            render(d.messageTemplate(), source.name(), target.name(), display(sv), display(tv))));
                }
            }
        }
    }

    /** Tổng source_field của nhóm nguồn × margin (công suất nguồn cần có). */
    private static long required(CompatibilityRule rule, List<Product> parts) {
        RuleDefinition d = rule.definition();
        int total = sumNumber(inCategory(parts, d.sourceCategory()), d.sourceField());
        double margin = d.margin() == null ? 1.0 : d.margin();
        return Math.round(total * margin);
    }

    private static void checkWattage(CompatibilityRule rule, List<Product> parts, List<Issue> issues) {
        RuleDefinition d = rule.definition();
        long required = required(rule, parts);
        for (Product psu : distinct(inCategory(parts, d.targetCategory()))) {
            Object wattage = psu.compatValue(d.targetField());
            if (wattage instanceof Number w && required > w.doubleValue()) {
                issues.add(new Issue(rule.code(), rule.severity(),
                        render(d.messageTemplate(), "cấu hình", psu.name(), String.valueOf(required), display(wattage))));
            }
        }
    }

    /** Tổng của nhóm nguồn so với sức chứa của từng linh kiện đích; nhóm nguồn không khai thông số thì bỏ qua. */
    private static void checkSum(CompatibilityRule rule, List<Product> parts, List<Issue> issues) {
        RuleDefinition d = rule.definition();
        List<Product> sources = inCategory(parts, d.sourceCategory()).stream()
                .filter(p -> p.compatValue(d.sourceField()) instanceof Number).toList();
        if (sources.isEmpty()) {
            return;
        }
        int total = sumNumber(sources, d.sourceField());
        for (Product target : distinct(inCategory(parts, d.targetCategory()))) {
            Object capacity = target.compatValue(d.targetField());
            if (capacity instanceof Number c && total > c.doubleValue()) {
                issues.add(new Issue(rule.code(), rule.severity(),
                        render(d.messageTemplate(), d.sourceCategory(), target.name(), String.valueOf(total),
                                display(capacity))));
            }
        }
    }

    private static void checkCount(CompatibilityRule rule, List<Product> parts, List<Issue> issues) {
        RuleDefinition d = rule.definition();
        if (d.maxCount() == null) {
            return;
        }
        int count = inCategory(parts, d.sourceCategory()).size();
        if (count > d.maxCount()) {
            issues.add(new Issue(rule.code(), rule.severity(),
                    render(d.messageTemplate(), d.sourceCategory(), "cấu hình", String.valueOf(count),
                            String.valueOf(d.maxCount()))));
        }
    }

    // ------------------------------------------------------------------

    private static List<Product> inCategory(List<Product> parts, String category) {
        return parts.stream().filter(p -> "*".equals(category) || Objects.equals(p.categoryCode(), category)).toList();
    }

    private static List<Product> distinct(List<Product> parts) {
        return new ArrayList<>(new LinkedHashSet<>(parts));
    }

    private static int sumNumber(List<Product> parts, String field) {
        return parts.stream()
                .map(p -> p.compatValue(field))
                .filter(Number.class::isInstance)
                .mapToInt(v -> ((Number) v).intValue())
                .sum();
    }

    private static boolean overlaps(Object a, Object b) {
        Collection<?> left = a instanceof Collection<?> c ? c : List.of(a);
        Collection<?> right = b instanceof Collection<?> c ? c : List.of(b);
        return left.stream().anyMatch(x -> right.stream().anyMatch(y -> Objects.equals(str(x), str(y))));
    }

    private static boolean lte(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return x.doubleValue() <= y.doubleValue();
        }
        return true;   // không phải số: không đủ dữ liệu để kết luận
    }

    private static String str(Object v) {
        return v == null ? null : v.toString().trim().toUpperCase();
    }

    private static String display(Object v) {
        return v instanceof Collection<?> c
                ? c.stream().map(String::valueOf).collect(Collectors.joining("/"))
                : String.valueOf(v);
    }

    private static String render(String template, String source, String target, String sv, String tv) {
        String t = template == null ? "{source} không tương thích {target}" : template;
        return t.replace("{source}", source).replace("{target}", target).replace("{sv}", sv).replace("{tv}", tv);
    }
}
