package com.pcshop.ai.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Nội dung một sản phẩm trong kho tri thức (value object). KHÔNG chứa giá / tồn kho: hai thứ này luôn lấy realtime
 * qua tool calling (getPrice, checkStock), vì vector store không cập nhật kịp.
 */
public record ProductKnowledge(String sku, String name, String categoryCode, String brandCode, String shortDescription,
                               String description, Map<String, Object> specs, Map<String, Object> compat,
                               List<String> tags, Integer warrantyMonths) {

    /** Văn bản đem đi embed. */
    public String text() {
        StringBuilder sb = new StringBuilder()
                .append("Sản phẩm: ").append(name).append('\n')
                .append("Mã SKU: ").append(sku).append('\n')
                .append("Danh mục: ").append(categoryCode).append(". Thương hiệu: ").append(brandCode).append('\n');
        appendIfPresent(sb, "Mô tả ngắn", shortDescription);
        appendIfPresent(sb, "Mô tả", description);
        if (specs != null && !specs.isEmpty()) {
            sb.append("Thông số: ").append(specs).append('\n');
        }
        if (compat != null && !compat.isEmpty()) {
            sb.append("Thông số tương thích: ").append(compat).append('\n');
        }
        if (tags != null && !tags.isEmpty()) {
            sb.append("Phù hợp: ").append(String.join(", ", tags)).append('\n');
        }
        if (warrantyMonths != null) {
            sb.append("Bảo hành: ").append(warrantyMonths).append(" tháng\n");
        }
        return sb.toString();
    }

    /** Metadata để lọc khi truy xuất. */
    public Map<String, Object> metadata() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sku", sku);
        metadata.put("category", categoryCode);
        metadata.put("brand", brandCode);
        return metadata;
    }

    private static void appendIfPresent(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append(label).append(": ").append(value.strip()).append('\n');
        }
    }
}
