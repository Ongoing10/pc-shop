package com.pcshop.catalog.domain.compatibility;

import java.time.Instant;

/**
 * Aggregate luật tương thích TẤT ĐỊNH cho rule engine. Không xóa: tắt luật = {@link #setActive}(false).
 * {@code id} là ObjectId dạng hex.
 */
public final class CompatibilityRule {

    public static final int ERROR = 1;
    public static final int WARNING = 2;

    private final String id;
    private final String code;
    private RuleDefinition definition;
    private boolean active;
    private final Instant createdAt;
    private Instant updatedAt;

    private CompatibilityRule(String id, String code, RuleDefinition definition, boolean active, Instant createdAt,
                              Instant updatedAt) {
        this.id = id;
        this.code = code;
        this.definition = definition;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static CompatibilityRule define(String code, RuleDefinition definition, Instant now) {
        return new CompatibilityRule(null, code, definition, true, now, now);
    }

    public static CompatibilityRule restore(String id, String code, RuleDefinition definition, boolean active,
                                            Instant createdAt, Instant updatedAt) {
        return new CompatibilityRule(id, code, definition, active, createdAt, updatedAt);
    }

    public void redefine(RuleDefinition definition, Instant now) {
        this.definition = definition;
        updatedAt = now;
    }

    public void setActive(boolean active, Instant now) {
        this.active = active;
        updatedAt = now;
    }

    /** Mức độ; không khai thì coi là ERROR. */
    public int severity() {
        return definition.severity() == null ? ERROR : definition.severity();
    }

    public String id() { return id; }
    public String code() { return code; }
    public RuleDefinition definition() { return definition; }
    public RuleType ruleType() { return definition.ruleType(); }
    public boolean isActive() { return active; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
