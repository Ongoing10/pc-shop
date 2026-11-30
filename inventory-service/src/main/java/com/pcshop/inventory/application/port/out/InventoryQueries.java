package com.pcshop.inventory.application.port.out;

import com.pcshop.contracts.PageResponse;
import com.pcshop.inventory.application.view.InventoryView;
import com.pcshop.inventory.application.view.StockMovementView;
import com.pcshop.inventory.application.view.WarehouseView;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Read model của trang admin kho: đọc thẳng bảng ra view, không dựng aggregate. */
public interface InventoryQueries {

    /** Dòng tồn theo SKU rồi kho; lowStock = có thể bán không vượt mức tối thiểu. */
    PageResponse<InventoryView> search(Long warehouseId, boolean lowStock, int page, int size);

    /** Như {@link #search}, tối đa {@code limit + 1} dòng (export kiểm tra vượt giới hạn). */
    List<InventoryView> searchAll(Long warehouseId, boolean lowStock, int limit);

    List<InventoryView> lowStock();

    List<InventoryView> byIds(Collection<Long> ids);

    /** Lọc theo SKU và khoảng ngày [from, to] (tham số nào null thì bỏ qua), mới nhất trước. */
    PageResponse<StockMovementView> movements(String sku, LocalDate from, LocalDate to, int page, int size);

    /** Mọi kho kể cả đã tắt, theo mã. */
    List<WarehouseView> warehouses();

    Optional<WarehouseView> warehouse(Long id);

    List<WarehouseView> warehousesByIds(Collection<Long> ids);
}
