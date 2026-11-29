package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.BrandRepository;
import com.pcshop.catalog.application.port.out.CategoryRepository;
import com.pcshop.catalog.application.port.out.ProductEventPublisher;
import com.pcshop.catalog.application.port.out.ProductRepository;
import com.pcshop.catalog.application.view.ProductView;
import com.pcshop.catalog.domain.Slugs;
import com.pcshop.catalog.domain.product.PriceChange;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.catalog.domain.product.ProductDetails;
import com.pcshop.catalog.domain.product.ProductImage;
import com.pcshop.catalog.domain.product.ProductStatus;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Use case quản trị sản phẩm (permission product:write kiểm tra ở resource, {@link AuthUser} truyền vào).
 * Quy tắc trạng thái / giá nằm trong aggregate {@link Product}; ở đây kiểm tra tham chiếu (danh mục, thương hiệu,
 * slug trùng), lưu, ghi lịch sử giá và báo ai-service. Mongo standalone không có transaction nhiều document:
 * kiểm tra hết rồi mới ghi; nếu Mongo lỗi giữa bước ghi thì có thể chỉ một phần được lưu (log lại để xử lý tay).
 */
@ApplicationScoped
public class ProductAppService {

    private static final Logger log = Logger.getLogger(ProductAppService.class);

    /** Dữ liệu nhập khi tạo/sửa sản phẩm (sku, price, status chỉ dùng lúc tạo). */
    public record ProductInput(String sku, String name, String slug, String categoryCode, String brandCode,
                               String shortDescription, String description, BigDecimal price,
                               BigDecimal originalPrice, List<ProductImage> images, Map<String, Object> specs,
                               Map<String, Object> compat, List<String> tags, Integer warrantyMonths,
                               Integer status) {
    }

    /** Một dòng của API đổi giá hàng loạt. */
    public record PriceInput(String sku, BigDecimal price, BigDecimal originalPrice) {
    }

    public record BulkSaveResult(int created, int updated, List<ProductView> products) {
    }

    /** Kết quả ghi một dòng import Excel. */
    public enum ImportOutcome { CREATED, UPDATED }

    @Inject
    ProductRepository products;

    @Inject
    CategoryRepository categories;

    @Inject
    BrandRepository brands;

    @Inject
    ProductEventPublisher events;

    public ProductView create(AuthUser user, ProductInput in) {
        if (products.findBySku(in.sku()).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "SKU đã tồn tại: " + in.sku());
        }
        Product saved = products.insert(Product.create(in.sku(), details(in, null), in.price(), in.status(),
                actor(user), Instant.now()));
        products.recordPrice(saved.initialPrice());
        events.contentChanged(saved);
        return ProductView.of(saved);
    }

    public ProductView update(AuthUser user, String sku, ProductInput in) {
        Product p = find(sku);
        p.edit(details(in, sku), actor(user), Instant.now());
        products.saveEditable(p);
        events.contentChanged(p);             // ai-service tự bỏ qua nếu nội dung không đổi
        return ProductView.of(p);
    }

    public ProductView changeStatus(AuthUser user, String sku, int status) {
        Product p = find(sku);
        boolean withdrawn = p.changeStatus(ProductStatus.of(status), actor(user), Instant.now());
        products.saveEditable(p);
        announce(p, withdrawn);
        return ProductView.of(p);
    }

    /** Đổi trạng thái nhiều sản phẩm (thay cho xóa hàng loạt), "tất cả hoặc không". */
    public List<ProductView> changeStatusAll(AuthUser user, List<String> skus, int status) {
        BulkErrors errors = BulkErrors.check(skus);
        ProductStatus to = ProductStatus.of(status);
        List<Product> found = products.findBySkus(skus);
        missing(skus, found, errors);
        found.forEach(p -> errors.tryRun(p.sku(), () -> p.checkStatusChange(to)));
        errors.throwIfAny();
        Instant now = Instant.now();
        Map<Product, Boolean> withdrawn = new LinkedHashMap<>();
        found.forEach(p -> withdrawn.put(p, p.changeStatus(to, actor(user), now)));
        found.forEach(products::saveEditable);
        withdrawn.forEach(this::announce);
        return found.stream().map(ProductView::of).toList();
    }

    /** Đổi giá, ghi thêm lịch sử giá nếu giá đổi. */
    public ProductView changePrice(AuthUser user, String sku, BigDecimal newPrice, BigDecimal originalPrice,
                                   String reason) {
        Product p = find(sku);
        Optional<PriceChange> change = p.changePrice(newPrice, originalPrice, reason, actor(user), Instant.now());
        products.saveEditable(p);
        change.ifPresent(this::recordPrice);
        return ProductView.of(p);
    }

    /** Đổi giá nhiều sản phẩm cùng một lý do (vd khuyến mãi), "tất cả hoặc không". */
    public List<ProductView> changePriceAll(AuthUser user, List<PriceInput> items, String reason) {
        List<String> skus = items.stream().map(PriceInput::sku).toList();
        BulkErrors errors = BulkErrors.check(skus);
        Map<String, Product> found = new LinkedHashMap<>();
        products.findBySkus(skus).forEach(p -> found.put(p.sku(), p));
        missing(skus, List.copyOf(found.values()), errors);
        for (PriceInput item : items) {
            Product p = found.get(item.sku());
            if (p != null) {
                errors.tryRun(item.sku(), () -> p.checkPriceChange(item.price(), item.originalPrice()));
            }
        }
        errors.throwIfAny();
        Instant now = Instant.now();
        List<PriceChange> changes = new ArrayList<>();
        for (PriceInput item : items) {
            found.get(item.sku()).changePrice(item.price(), item.originalPrice(), reason, actor(user), now)
                    .ifPresent(changes::add);
        }
        found.values().forEach(products::saveEditable);
        changes.forEach(this::recordPrice);
        return found.values().stream().map(ProductView::of).toList();
    }

    /**
     * Tạo mới hoặc sửa thông tin nhiều sản phẩm (nhập catalog), "tất cả hoặc không".
     * SKU đã có: sửa thông tin, đổi giá nếu {@code price} khác (ghi lịch sử BULK_IMPORT), KHÔNG đổi trạng thái.
     */
    public BulkSaveResult saveAll(AuthUser user, List<ProductInput> inputs) {
        List<String> skus = inputs.stream().map(ProductInput::sku).toList();
        BulkErrors errors = BulkErrors.check(skus);
        Map<String, Product> existing = new LinkedHashMap<>();
        products.findBySkus(skus).forEach(p -> existing.put(p.sku(), p));

        Instant now = Instant.now();
        String actor = actor(user);
        List<Product> toCreate = new ArrayList<>();
        List<Product> toUpdate = new ArrayList<>();
        List<PriceChange> changes = new ArrayList<>();
        Set<String> slugs = new HashSet<>();
        for (ProductInput in : inputs) {
            errors.tryRun(in.sku(), () -> {
                Product current = existing.get(in.sku());
                ProductDetails d = details(in, current == null ? null : in.sku());
                if (!slugs.add(d.slug())) {
                    throw new BusinessException(ErrorCode.CONFLICT, "Slug bị trùng trong danh sách: " + d.slug());
                }
                if (current == null) {
                    toCreate.add(Product.create(in.sku(), d, in.price(), in.status(), actor, now));
                    return;
                }
                current.edit(d, actor, now);
                current.reprice(in.price(), "BULK_IMPORT", actor, now).ifPresent(changes::add);
                toUpdate.add(current);
            });
        }
        errors.throwIfAny();

        List<Product> created;
        try {
            created = toCreate.isEmpty() ? List.of() : products.insertAll(toCreate);
            toUpdate.forEach(products::saveEditable);
        } catch (RuntimeException e) {
            log.errorf(e, "Lưu hàng loạt %d sản phẩm lỗi giữa chừng, kiểm tra lại các SKU %s", inputs.size(), skus);
            throw e;
        }
        created.forEach(p -> recordPrice(p.initialPrice()));
        changes.forEach(this::recordPrice);
        List<Product> saved = new ArrayList<>(created);
        saved.addAll(toUpdate);
        saved.forEach(events::contentChanged);
        return new BulkSaveResult(created.size(), toUpdate.size(), saved.stream().map(ProductView::of).toList());
    }

    /**
     * Ghi MỘT dòng import Excel: mỗi dòng độc lập, khác {@link #saveAll}. Bên gọi đã kiểm tra dữ liệu và dựng
     * {@code in} đầy đủ (với sản phẩm đã có: mang sẵn ảnh / mô tả / slug cũ, specs/compat đã gộp).
     * Sửa: KHÔNG đổi trạng thái; giá đổi thì ghi lịch sử reason IMPORT.
     */
    public ImportOutcome saveImported(AuthUser user, ProductInput in, Product existing) {
        Instant now = Instant.now();
        if (existing == null) {
            Product saved = products.insert(Product.create(in.sku(), details(in, null), in.price(), in.status(),
                    actor(user), now));
            products.recordPrice(saved.initialPrice());
            events.contentChanged(saved);
            return ImportOutcome.CREATED;
        }
        existing.edit(details(in, existing.sku()), actor(user), now);
        Optional<PriceChange> change = existing.reprice(in.price(), "IMPORT", actor(user), now);
        products.saveEditable(existing);
        change.ifPresent(this::recordPrice);
        events.contentChanged(existing);
        return ImportOutcome.UPDATED;
    }

    // ------------------------------------------------------------------

    /** Kiểm tra tham chiếu (danh mục, thương hiệu đang hoạt động; slug chưa ai dùng) rồi dựng value object. */
    private ProductDetails details(ProductInput in, String exceptSku) {
        categories.findActiveByCode(in.categoryCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                        "Danh mục không tồn tại hoặc đã ẩn: " + in.categoryCode()));
        boolean hasBrand = in.brandCode() != null && !in.brandCode().isBlank();
        if (hasBrand) {
            brands.findActiveByCode(in.brandCode())
                    .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                            "Thương hiệu không tồn tại hoặc đã ẩn: " + in.brandCode()));
        }
        String slug = Slugs.orFrom(in.slug(), in.name());
        if (products.existsBySlugExcept(slug, exceptSku)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Slug đã được dùng: " + slug);
        }
        return new ProductDetails(in.name(), slug, in.categoryCode(), hasBrand ? in.brandCode() : null,
                in.shortDescription(), in.description(), in.originalPrice(), in.images(),
                in.specs() == null ? Map.of() : in.specs(), in.compat(), in.tags(), in.warrantyMonths());
    }

    private void announce(Product p, boolean withdrawn) {
        if (withdrawn) {
            events.withdrawn(p);
        } else {
            events.contentChanged(p);         // vd HIDDEN → ACTIVE: đưa lại vào kho tri thức
        }
    }

    private void recordPrice(PriceChange change) {
        try {
            products.recordPrice(change);
        } catch (RuntimeException e) {
            log.errorf(e, "Đã đổi giá %s (%s → %s) nhưng không ghi được price_histories", change.sku(),
                    change.oldPrice(), change.newPrice());
            throw e;
        }
    }

    private Product find(String sku) {
        return products.findBySku(sku).orElseThrow(() -> BusinessException.notFound("sản phẩm", sku));
    }

    private static void missing(List<String> skus, List<Product> found, BulkErrors errors) {
        Set<String> foundSkus = new HashSet<>();
        found.forEach(p -> foundSkus.add(p.sku()));
        skus.stream().filter(sku -> !foundSkus.contains(sku))
                .forEach(sku -> errors.add(sku, "Không tìm thấy sản phẩm"));
    }

    private static String actor(AuthUser user) {
        return user.id().toString();
    }
}
