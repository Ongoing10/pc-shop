package com.pcshop.catalog.domain.build;

import com.pcshop.catalog.domain.compatibility.CompatibilityReport;
import com.pcshop.kernel.DomainException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Aggregate cấu hình PC đã lưu (PC Builder): danh sách linh kiện kèm giá lúc lưu và kết quả của rule engine.
 * Xem: chủ cấu hình, nhân viên, hoặc ai cũng xem nếu công khai. Sửa/xóa: chỉ chủ cấu hình.
 * Xóa thật (đơn hàng đặt từ cấu hình đã có snapshot linh kiện). {@code id} là ObjectId dạng hex.
 */
public final class PcBuild {

    /** Một linh kiện (value object), giá chụp lúc lưu. */
    public record Item(String slot, String productId, String sku, String name, Integer quantity,
                       BigDecimal priceAtTime) {

        BigDecimal lineTotal() {
            return priceAtTime.multiply(BigDecimal.valueOf(quantity));
        }
    }

    /** Kết quả kiểm tra tương thích lúc lưu (value object). */
    public record Compatibility(Boolean isCompatible, Instant checkedAt, List<CompatibilityReport.Issue> issues) {
    }

    private final String id;
    private final String code;
    private final String userId;
    private String name;
    private String purpose;
    private BigDecimal budget;
    private List<Item> items;
    private BigDecimal totalPrice;
    private Integer estimatedWattage;
    private Integer requiredWattage;
    private Compatibility compatibility;
    private final Boolean aiGenerated;
    private Boolean isPublic;
    private final Instant createdAt;
    private Instant updatedAt;

    private PcBuild(String id, String code, String userId, String name, String purpose, BigDecimal budget,
                    List<Item> items, BigDecimal totalPrice, Integer estimatedWattage, Integer requiredWattage,
                    Compatibility compatibility, Boolean aiGenerated, Boolean isPublic, Instant createdAt,
                    Instant updatedAt) {
        this.id = id;
        this.code = code;
        this.userId = userId;
        this.name = name;
        this.purpose = purpose;
        this.budget = budget;
        this.items = items;
        this.totalPrice = totalPrice;
        this.estimatedWattage = estimatedWattage;
        this.requiredWattage = requiredWattage;
        this.compatibility = compatibility;
        this.aiGenerated = aiGenerated;
        this.isPublic = isPublic;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Cấu hình mới của {@code userId}, rồi gọi {@link #assemble} để gắn linh kiện. */
    public static PcBuild start(String code, String userId, Instant now) {
        return new PcBuild(null, code, userId, null, null, null, List.of(), BigDecimal.ZERO, null, null, null, false,
                false, now, now);
    }

    public static PcBuild restore(String id, String code, String userId, String name, String purpose,
                                  BigDecimal budget, List<Item> items, BigDecimal totalPrice,
                                  Integer estimatedWattage, Integer requiredWattage, Compatibility compatibility,
                                  Boolean aiGenerated, Boolean isPublic, Instant createdAt, Instant updatedAt) {
        return new PcBuild(id, code, userId, name, purpose, budget, items, totalPrice, estimatedWattage,
                requiredWattage, compatibility, aiGenerated, isPublic, createdAt, updatedAt);
    }

    /**
     * Gắn linh kiện (giá hiện tại) và kết quả rule engine cho đúng danh sách đó; tổng tiền tự tính.
     *
     * @param purpose GAMING, DESIGN, OFFICE, AI_ML, STREAMING
     */
    public void assemble(String name, String purpose, BigDecimal budget, boolean isPublic, List<Item> items,
                         CompatibilityReport report, Instant now) {
        if (items.isEmpty()) {
            throw DomainException.rule("Cấu hình phải có ít nhất một linh kiện");
        }
        this.name = name;
        this.purpose = purpose;
        this.budget = budget;
        this.isPublic = isPublic;
        this.items = List.copyOf(items);
        this.totalPrice = items.stream().map(Item::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.estimatedWattage = report.estimatedWattage();
        this.requiredWattage = report.requiredWattage();
        this.compatibility = new Compatibility(report.compatible(), now, report.issues());
        this.updatedAt = now;
    }

    /** Chủ cấu hình, nhân viên, hoặc ai cũng được nếu công khai. {@code viewer} null = khách vãng lai. */
    public boolean isVisibleTo(String viewer, boolean staff) {
        return Boolean.TRUE.equals(isPublic) || staff || (viewer != null && viewer.equals(userId));
    }

    public boolean isOwnedBy(String user) {
        return userId.equals(user);
    }

    public void requireOwner(String user) {
        if (!isOwnedBy(user)) {
            throw DomainException.forbidden("Đây không phải cấu hình của bạn");
        }
    }

    public String id() { return id; }
    public String code() { return code; }
    public String userId() { return userId; }
    public String name() { return name; }
    public String purpose() { return purpose; }
    public BigDecimal budget() { return budget; }
    public List<Item> items() { return items; }
    public BigDecimal totalPrice() { return totalPrice; }
    public Integer estimatedWattage() { return estimatedWattage; }
    public Integer requiredWattage() { return requiredWattage; }
    public Compatibility compatibility() { return compatibility; }
    public Boolean aiGenerated() { return aiGenerated; }
    public Boolean isPublic() { return isPublic; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
