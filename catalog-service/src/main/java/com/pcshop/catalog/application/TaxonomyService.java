package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.BrandRepository;
import com.pcshop.catalog.application.port.out.CategoryRepository;
import com.pcshop.catalog.application.view.CatalogViews.BrandView;
import com.pcshop.catalog.application.view.CatalogViews.CategoryView;
import com.pcshop.catalog.domain.Slugs;
import com.pcshop.catalog.domain.category.Brand;
import com.pcshop.catalog.domain.category.Category;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Use case danh mục và thương hiệu (cách phân loại sản phẩm). Không xóa: "xóa" = tắt.
 * Quyền product:write cho các thao tác quản trị kiểm tra ở resource.
 */
@ApplicationScoped
public class TaxonomyService {

    @Inject
    CategoryRepository categories;

    @Inject
    BrandRepository brands;

    // ------------------------------------------------------------------ danh mục

    public List<CategoryView> activeCategories() {
        return categories.listActive().stream().map(CategoryView::of).toList();
    }

    public CategoryView activeCategory(String code) {
        return categories.findActiveByCode(code).map(CategoryView::of)
                .orElseThrow(() -> BusinessException.notFound("danh mục", code));
    }

    /** Danh mục đang hoạt động (aggregate, cho import Excel). */
    public Optional<Category> findActiveCategory(String code) {
        return categories.findActiveByCode(code);
    }

    public Optional<Category> findCategory(String code) {
        return categories.findByCode(code);
    }

    /** Cả danh mục đang ẩn (để bật lại). */
    public List<CategoryView> allCategories() {
        return categories.listAll().stream().map(CategoryView::of).toList();
    }

    public CategoryView category(String code) {
        return CategoryView.of(findCategoryOrThrow(code));
    }

    public CategoryView createCategory(AuthUser user, String code, String name, String slug, String pcSlot,
                                       Integer sortOrder) {
        if (categories.findByCode(code).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã danh mục đã tồn tại: " + code);
        }
        Category c = Category.create(code, name, categorySlug(slug, name, code), pcSlot, sortOrder,
                user.id().toString(), Instant.now());
        return CategoryView.of(categories.insert(c));
    }

    public CategoryView updateCategory(AuthUser user, String code, String name, String slug, String pcSlot,
                                       Integer sortOrder) {
        Category c = findCategoryOrThrow(code);
        c.rename(name, categorySlug(slug, name, code), pcSlot, sortOrder, user.id().toString(), Instant.now());
        categories.update(c);
        return CategoryView.of(c);
    }

    public CategoryView setCategoryActive(AuthUser user, String code, boolean active) {
        Category c = findCategoryOrThrow(code);
        c.setActive(active, user.id().toString(), Instant.now());
        categories.update(c);
        return CategoryView.of(c);
    }

    /** Ẩn/hiện nhiều danh mục; mã nào không tồn tại thì không đổi gì. */
    public List<CategoryView> setCategoriesActive(AuthUser user, List<String> codes, boolean active) {
        BulkErrors errors = BulkErrors.check(codes);
        List<Category> found = categories.findByCodes(codes);
        errors.missing(codes, found.stream().map(Category::code).toList(), "Không tìm thấy").throwIfAny();
        Instant now = Instant.now();
        found.forEach(c -> {
            c.setActive(active, user.id().toString(), now);
            categories.update(c);
        });
        return found.stream().map(CategoryView::of).toList();
    }

    private String categorySlug(String slug, String name, String code) {
        String finalSlug = Slugs.orFrom(slug, name);
        if (categories.existsBySlugExcept(finalSlug, code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Slug đã được dùng: " + finalSlug);
        }
        return finalSlug;
    }

    private Category findCategoryOrThrow(String code) {
        return categories.findByCode(code).orElseThrow(() -> BusinessException.notFound("danh mục", code));
    }

    // ------------------------------------------------------------------ thương hiệu

    public List<BrandView> activeBrands() {
        return brands.listActive().stream().map(BrandView::of).toList();
    }

    /** Thương hiệu đang hoạt động (aggregate, cho import Excel). */
    public List<Brand> activeBrandList() {
        return brands.listActive();
    }

    public BrandView activeBrand(String code) {
        return brands.findActiveByCode(code).map(BrandView::of)
                .orElseThrow(() -> BusinessException.notFound("thương hiệu", code));
    }

    public List<BrandView> allBrands() {
        return brands.listAll().stream().map(BrandView::of).toList();
    }

    public BrandView brand(String code) {
        return BrandView.of(findBrandOrThrow(code));
    }

    public BrandView createBrand(String code, String name, String slug, String logoUrl) {
        if (brands.findByCode(code).isPresent()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã thương hiệu đã tồn tại: " + code);
        }
        return BrandView.of(brands.insert(Brand.create(code, name, brandSlug(slug, name, code), logoUrl, Instant.now())));
    }

    public BrandView updateBrand(String code, String name, String slug, String logoUrl) {
        Brand b = findBrandOrThrow(code);
        b.rename(name, brandSlug(slug, name, code), logoUrl, Instant.now());
        brands.update(b);
        return BrandView.of(b);
    }

    public BrandView setBrandActive(String code, boolean active) {
        Brand b = findBrandOrThrow(code);
        b.setActive(active, Instant.now());
        brands.update(b);
        return BrandView.of(b);
    }

    public List<BrandView> setBrandsActive(List<String> codes, boolean active) {
        BulkErrors errors = BulkErrors.check(codes);
        List<Brand> found = brands.findByCodes(codes);
        errors.missing(codes, found.stream().map(Brand::code).toList(), "Không tìm thấy").throwIfAny();
        Instant now = Instant.now();
        found.forEach(b -> {
            b.setActive(active, now);
            brands.update(b);
        });
        return found.stream().map(BrandView::of).toList();
    }

    private String brandSlug(String slug, String name, String code) {
        String finalSlug = Slugs.orFrom(slug, name);
        if (brands.existsBySlugExcept(finalSlug, code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Slug đã được dùng: " + finalSlug);
        }
        return finalSlug;
    }

    private Brand findBrandOrThrow(String code) {
        return brands.findByCode(code).orElseThrow(() -> BusinessException.notFound("thương hiệu", code));
    }
}
