package com.pcshop.catalog.domain.category;

import java.time.Instant;

/** Aggregate thương hiệu. Không xóa vì sản phẩm tham chiếu: ngừng dùng = tắt. {@code id} là ObjectId dạng hex. */
public final class Brand {

    private final String id;
    private final String code;
    private String name;
    private String slug;
    private String logoUrl;
    private boolean active;
    private final Instant createdAt;
    private Instant updatedAt;

    private Brand(String id, String code, String name, String slug, String logoUrl, boolean active, Instant createdAt,
                  Instant updatedAt) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.slug = slug;
        this.logoUrl = logoUrl;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** @param slug đã chuẩn hóa và kiểm tra trùng */
    public static Brand create(String code, String name, String slug, String logoUrl, Instant now) {
        return new Brand(null, code, name, slug, logoUrl, true, now, now);
    }

    public static Brand restore(String id, String code, String name, String slug, String logoUrl, boolean active,
                                Instant createdAt, Instant updatedAt) {
        return new Brand(id, code, name, slug, logoUrl, active, createdAt, updatedAt);
    }

    public void rename(String name, String slug, String logoUrl, Instant now) {
        this.name = name;
        this.slug = slug;
        this.logoUrl = logoUrl;
        updatedAt = now;
    }

    public void setActive(boolean active, Instant now) {
        this.active = active;
        updatedAt = now;
    }

    public String id() { return id; }
    public String code() { return code; }
    public String name() { return name; }
    public String slug() { return slug; }
    public String logoUrl() { return logoUrl; }
    public boolean isActive() { return active; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
