package com.pcshop.catalog.domain.category;

import java.time.Instant;
import java.util.List;

/**
 * Aggregate danh mục linh kiện (CPU, MAINBOARD...): tên, slug, ô trong PC Builder, bộ thông số ({@link SpecField}).
 * Không xóa: ẩn danh mục = {@link #deactivate}. {@code id} là ObjectId dạng hex.
 */
public final class Category {

    private final String id;
    private final String code;
    private String name;
    private String slug;
    private String pcSlot;
    private Integer sortOrder;
    private boolean active;
    private final List<SpecField> specSchema;
    private final String createdBy;
    private final Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;

    private Category(String id, String code, String name, String slug, String pcSlot, Integer sortOrder,
                     boolean active, List<SpecField> specSchema, String createdBy, Instant createdAt,
                     String updatedBy, Instant updatedAt) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.slug = slug;
        this.pcSlot = pcSlot;
        this.sortOrder = sortOrder;
        this.active = active;
        this.specSchema = specSchema;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.updatedBy = updatedBy;
        this.updatedAt = updatedAt;
    }

    /** @param slug đã chuẩn hóa và kiểm tra trùng */
    public static Category create(String code, String name, String slug, String pcSlot, Integer sortOrder,
                                  String actor, Instant now) {
        return new Category(null, code, name, slug, pcSlot, sortOrder, true, null, actor, now, actor, now);
    }

    public static Category restore(String id, String code, String name, String slug, String pcSlot,
                                   Integer sortOrder, boolean active, List<SpecField> specSchema, String createdBy,
                                   Instant createdAt, String updatedBy, Instant updatedAt) {
        return new Category(id, code, name, slug, pcSlot, sortOrder, active, specSchema, createdBy, createdAt,
                updatedBy, updatedAt);
    }

    public void rename(String name, String slug, String pcSlot, Integer sortOrder, String actor, Instant now) {
        this.name = name;
        this.slug = slug;
        this.pcSlot = pcSlot;
        this.sortOrder = sortOrder;
        touch(actor, now);
    }

    public void setActive(boolean active, String actor, Instant now) {
        this.active = active;
        touch(actor, now);
    }

    /** Thông số của danh mục (rỗng nếu chưa khai). */
    public List<SpecField> schema() {
        return specSchema == null ? List.of() : specSchema;
    }

    private void touch(String actor, Instant now) {
        updatedBy = actor;
        updatedAt = now;
    }

    public String id() { return id; }
    public String code() { return code; }
    public String name() { return name; }
    public String slug() { return slug; }
    public String pcSlot() { return pcSlot; }
    public Integer sortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
    public List<SpecField> specSchema() { return specSchema; }
    public String createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public String updatedBy() { return updatedBy; }
    public Instant updatedAt() { return updatedAt; }
}
