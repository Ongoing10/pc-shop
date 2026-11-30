package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.product.PriceChange;
import com.pcshop.catalog.domain.product.Product;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Lưu / nạp aggregate Product (Mongo, không có transaction nhiều document).
 * Lưu chỉ ghi các trường sửa được ($set/$unset), nên không đè số liệu context khác vừa cập nhật (sao, đã bán).
 */
public interface ProductRepository {

    Optional<Product> findBySku(String sku);

    List<Product> findBySkus(Collection<String> skus);

    /** Sản phẩm của một danh mục theo SKU (status null = mọi trạng thái), tối đa {@code limit}. */
    List<Product> findByCategory(String categoryCode, Integer status, int limit);

    /** Slug đã được sản phẩm khác (khác {@code exceptSku}, null = mọi sản phẩm) dùng. */
    boolean existsBySlugExcept(String slug, String exceptSku);

    /** Trả sản phẩm đã có id. */
    Product insert(Product product);

    List<Product> insertAll(List<Product> products);

    void saveEditable(Product product);

    void recordPrice(PriceChange change);

    /** Cộng (âm = trừ) số đã bán của một SKU, nguyên tử, không xuống dưới 0. */
    void addSold(String sku, int delta);

    /**
     * Ghi điểm sao mới nhất, chỉ khi bản này mới hơn bản đang lưu. false nếu bỏ qua (không có sản phẩm / bản cũ hơn).
     */
    boolean updateRating(String productId, double average, long count, Instant computedAt);
}
