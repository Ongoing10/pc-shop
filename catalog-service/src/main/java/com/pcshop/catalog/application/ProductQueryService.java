package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.ProductQueries;
import com.pcshop.catalog.application.port.out.ProductRepository;
import com.pcshop.catalog.application.view.Facets;
import com.pcshop.catalog.application.view.PriceHistoryView;
import com.pcshop.catalog.application.view.ProductFilter;
import com.pcshop.catalog.application.view.ProductSummary;
import com.pcshop.catalog.application.view.ProductView;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.PageResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/** Use case đọc sản phẩm: trang công khai (chỉ ACTIVE), API nội bộ theo SKU, trang admin. */
@ApplicationScoped
public class ProductQueryService {

    @Inject
    ProductQueries queries;

    @Inject
    ProductRepository products;

    public PageResponse<ProductView> searchActive(ProductFilter filter, int page, int size) {
        return queries.searchActive(filter, page, size);
    }

    public PageResponse<ProductView> fullTextSearch(String q, int page, int size) {
        if (q == null || q.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Thiếu từ khóa q");
        }
        return queries.fullText(q, page, size);
    }

    public Facets facets(String category) {
        return queries.facets(category);
    }

    public ProductView activeBySku(String sku) {
        return queries.activeBySku(sku).orElseThrow(() -> BusinessException.notFound("sản phẩm", sku));
    }

    /** Nhiều SKU một lần; bỏ qua DRAFT (chưa công bố). Bên gọi tự xử lý SKU không có trong kết quả. */
    public List<ProductSummary> batch(List<String> skus) {
        return products.findBySkus(new TreeSet<>(skus)).stream()
                .filter(p -> p.status().isPublished())
                .map(ProductSummary::of)
                .toList();
    }

    public List<PriceHistoryView> priceHistory(String sku) {
        activeBySku(sku);
        return queries.priceHistory(sku, 100);
    }

    // ------------------------------------------------------------------ admin

    public PageResponse<ProductView> adminSearch(Integer status, String category, String q, int page, int size) {
        return queries.adminSearch(status, category, q, page, size);
    }

    /** Chi tiết cho trang sửa của admin: thấy cả DRAFT/HIDDEN/DISCONTINUED. */
    public ProductView adminGet(String sku) {
        return ProductView.of(products.findBySku(sku).orElseThrow(() -> BusinessException.notFound("sản phẩm", sku)));
    }

    /** Aggregate theo SKU (import Excel dựng dữ liệu cập nhật từ sản phẩm hiện có). */
    public List<Product> findAllBySku(Collection<String> skus) {
        System.out.println("Start finding products by SKUs!");
        return products.findBySkus(skus);
    }

    public List<Product> findByCategory(String categoryCode, Integer status, int limit) {
        return products.findByCategory(categoryCode, status, limit);
    }

    public boolean slugTaken(String slug) {
        return products.existsBySlugExcept(slug, null);
    }
}
