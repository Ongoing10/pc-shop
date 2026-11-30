package com.pcshop.inventory.application.port.out;

import java.util.Collection;
import java.util.Map;

/** Sản phẩm trên catalog-service (bounded context khác), chỉ phần inventory cần. */
public interface ProductCatalogPort {

    record ProductRef(String productId, String sku, String name) {
    }

    /** Sản phẩm ĐÃ CÔNG BỐ (bỏ Nháp) theo SKU; SKU không có trong kết quả là không tồn tại hoặc chưa công bố. */
    Map<String, ProductRef> publishedBySku(Collection<String> skus);
}
