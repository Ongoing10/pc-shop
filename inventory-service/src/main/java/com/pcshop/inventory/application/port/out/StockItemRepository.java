package com.pcshop.inventory.application.port.out;

import com.pcshop.inventory.domain.stock.StockItem;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate StockItem (dòng tồn SKU × kho). Gọi trong transaction của use case. */
public interface StockItemRepository {

    List<StockItem> findBySku(String sku);

    List<StockItem> findBySkus(Collection<String> skus);

    Optional<StockItem> find(String sku, Long warehouseId);

    /** Trả dòng đã lưu (có id). Hai transaction sửa cùng dòng thì bên sau lỗi xung đột version khi flush. */
    StockItem save(StockItem item);

    /** Ghi xuống DB ngay (để xung đột version bật ra trong use case, và view đọc sau đó có cột audit mới). */
    void flush();
}
