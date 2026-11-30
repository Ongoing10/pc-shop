package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.application.view.Facets;
import com.pcshop.catalog.application.view.PriceHistoryView;
import com.pcshop.catalog.application.view.ProductFilter;
import com.pcshop.catalog.application.view.ProductView;
import com.pcshop.contracts.PageResponse;

import java.util.List;
import java.util.Optional;

/** Read model sản phẩm: lọc, tìm kiếm, facet bằng truy vấn Mongo, trả view cho API. */
public interface ProductQueries {

    /** Trang danh sách công khai (chỉ ACTIVE). */
    PageResponse<ProductView> searchActive(ProductFilter filter, int page, int size);

    /** Tìm theo text index (name, short_description, tags), xếp theo độ khớp, chỉ ACTIVE. */
    PageResponse<ProductView> fullText(String q, int page, int size);

    /** Giá trị cho bộ lọc của một danh mục (chỉ tính sản phẩm ACTIVE). */
    Facets facets(String category);

    /** Trang admin: mọi trạng thái; q tìm theo tên hoặc SKU. */
    PageResponse<ProductView> adminSearch(Integer status, String category, String q, int page, int size);

    Optional<ProductView> activeBySku(String sku);

    /** Mới nhất trước, tối đa {@code limit}. */
    List<PriceHistoryView> priceHistory(String sku, int limit);
}
