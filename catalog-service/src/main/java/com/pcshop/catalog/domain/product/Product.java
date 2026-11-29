package com.pcshop.catalog.domain.product;

import com.pcshop.kernel.DomainException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Aggregate root sản phẩm. Quy tắc: vòng đời trạng thái ({@link ProductStatus}), giá luôn &gt; 0 và mỗi lần đổi giá
 * sinh một {@link PriceChange}. rating_* (review-service) và sold_count (ordering) do context khác cập nhật bằng
 * lệnh nguyên tử của repository, aggregate chỉ đọc.
 * {@code id} là ObjectId dạng hex, null khi chưa lưu.
 */
public final class Product {

    private final String id;
    private final String sku;
    private ProductDetails details;
    private BigDecimal price;
    private ProductStatus status;
    private final Double ratingAvg;
    private final Integer ratingCount;
    private final Integer soldCount;
    private final String createdBy;
    private final Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;

    private Product(String id, String sku, ProductDetails details, BigDecimal price, ProductStatus status,
                    Double ratingAvg, Integer ratingCount, Integer soldCount, String createdBy, Instant createdAt,
                    String updatedBy, Instant updatedAt) {
        this.id = id;
        this.sku = sku;
        this.details = details;
        this.price = price;
        this.status = status;
        this.ratingAvg = ratingAvg;
        this.ratingCount = ratingCount;
        this.soldCount = soldCount;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.updatedBy = updatedBy;
        this.updatedAt = updatedAt;
    }

    /** Sản phẩm mới: phải có giá, chỉ ở DRAFT (mặc định) hoặc ACTIVE. */
    public static Product create(String sku, ProductDetails details, BigDecimal price, Integer status, String actor,
                                 Instant now) {
        if (price == null) {
            throw DomainException.rule("Sản phẩm mới phải có giá");
        }
        ProductStatus initial = status == null ? ProductStatus.DRAFT : ProductStatus.of(status);
        if (initial != ProductStatus.DRAFT && initial != ProductStatus.ACTIVE) {
            throw DomainException.rule("Sản phẩm mới chỉ được ở trạng thái DRAFT(1) hoặc ACTIVE(2)");
        }
        return new Product(null, sku, details, price, initial, null, 0, 0, actor, now, actor, now);
    }

    public static Product restore(String id, String sku, ProductDetails details, BigDecimal price,
                                  ProductStatus status, Double ratingAvg, Integer ratingCount, Integer soldCount,
                                  String createdBy, Instant createdAt, String updatedBy, Instant updatedAt) {
        return new Product(id, sku, details, price, status, ratingAvg, ratingCount, soldCount, createdBy, createdAt,
                updatedBy, updatedAt);
    }

    /** Sửa thông tin (giá và trạng thái đổi qua method riêng). */
    public void edit(ProductDetails details, String actor, Instant now) {
        this.details = details;
        touch(actor, now);
    }

    /** Kiểm tra trước (API hàng loạt gom lỗi từng sản phẩm rồi mới đổi). */
    public void checkStatusChange(ProductStatus to) {
        if (to == ProductStatus.DRAFT && status != ProductStatus.DRAFT) {
            throw DomainException.rule("Sản phẩm đã công bố không thể quay về DRAFT");
        }
    }

    /** @return true nếu sản phẩm vừa bị rút khỏi cửa hàng (đang bán / nháp → ẩn / ngừng bán) */
    public boolean changeStatus(ProductStatus to, String actor, Instant now) {
        checkStatusChange(to);
        boolean withdrawn = to.isWithdrawn() && (status == ProductStatus.ACTIVE || status == ProductStatus.DRAFT);
        status = to;
        touch(actor, now);
        return withdrawn;
    }

    /** Kiểm tra trước khi đổi giá: giá mới &gt; 0 và phải khác giá hiện tại (hoặc đổi giá gốc). */
    public void checkPriceChange(BigDecimal newPrice, BigDecimal originalPrice) {
        if (newPrice == null || newPrice.signum() <= 0) {
            throw DomainException.rule("Giá phải lớn hơn 0");
        }
        if (price != null && price.compareTo(newPrice) == 0
                && (originalPrice == null || originalPrice.equals(details.originalPrice()))) {
            throw DomainException.rule("Giá không thay đổi");
        }
    }

    /** Đổi giá (và giá gốc nếu có). Rỗng nếu chỉ đổi giá gốc (không ghi lịch sử giá). */
    public Optional<PriceChange> changePrice(BigDecimal newPrice, BigDecimal originalPrice, String reason,
                                             String actor, Instant now) {
        checkPriceChange(newPrice, originalPrice);
        if (originalPrice != null) {
            details = withOriginalPrice(details, originalPrice);
        }
        touch(actor, now);
        return reprice(newPrice, reason, actor, now);
    }

    /**
     * Đặt giá từ dữ liệu nhập (nhập catalog, import Excel) đã kiểm tra trước; {@code newPrice} null = giữ giá.
     * Rỗng nếu giá không đổi.
     */
    public Optional<PriceChange> reprice(BigDecimal newPrice, String reason, String actor, Instant now) {
        if (newPrice == null || (price != null && price.compareTo(newPrice) == 0)) {
            return Optional.empty();
        }
        BigDecimal old = price;
        price = newPrice;
        return Optional.of(new PriceChange(id, sku, old, newPrice, reason, actor, now));
    }

    /** Dòng đầu tiên của lịch sử giá (sau khi sản phẩm mới đã có id). */
    public PriceChange initialPrice() {
        return new PriceChange(id, sku, null, price, "INITIAL", createdBy, createdAt);
    }

    public boolean isActive() {
        return status == ProductStatus.ACTIVE;
    }

    /** Thông số chuẩn hóa cho rule engine; null nếu không khai. */
    public Object compatValue(String field) {
        Map<String, Object> compat = details.compat();
        return compat == null || field == null ? null : compat.get(field);
    }

    /** URL ảnh chính (ảnh is_primary, không có thì ảnh đầu tiên). */
    public String primaryImageUrl() {
        List<ProductImage> images = details.images();
        if (images == null || images.isEmpty()) {
            return null;
        }
        return images.stream().filter(i -> Boolean.TRUE.equals(i.isPrimary())).findFirst().orElse(images.get(0)).url();
    }

    private void touch(String actor, Instant now) {
        updatedBy = actor;
        updatedAt = now;
    }

    private static ProductDetails withOriginalPrice(ProductDetails d, BigDecimal originalPrice) {
        return new ProductDetails(d.name(), d.slug(), d.categoryCode(), d.brandCode(), d.shortDescription(),
                d.description(), originalPrice, d.images(), d.specs(), d.compat(), d.tags(), d.warrantyMonths());
    }

    public String id() { return id; }
    public String sku() { return sku; }
    public ProductDetails details() { return details; }
    public String name() { return details.name(); }
    public String categoryCode() { return details.categoryCode(); }
    public BigDecimal price() { return price; }
    public ProductStatus status() { return status; }
    public Double ratingAvg() { return ratingAvg; }
    public Integer ratingCount() { return ratingCount; }
    public Integer soldCount() { return soldCount; }
    public String createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public String updatedBy() { return updatedBy; }
    public Instant updatedAt() { return updatedAt; }
}
