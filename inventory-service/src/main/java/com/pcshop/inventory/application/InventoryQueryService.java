package com.pcshop.inventory.application;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.PageResponse;
import com.pcshop.inventory.application.port.out.InventoryQueries;
import com.pcshop.inventory.application.port.out.ProductCatalogPort;
import com.pcshop.inventory.application.port.out.StockItemRepository;
import com.pcshop.inventory.application.port.out.WarehouseRepository;
import com.pcshop.inventory.application.view.InventoryView;
import com.pcshop.inventory.application.view.StockMovementView;
import com.pcshop.inventory.application.view.StockResponse;
import com.pcshop.inventory.application.view.WarehouseView;
import com.pcshop.inventory.domain.stock.StockItem;
import com.pcshop.inventory.domain.warehouse.Warehouse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Use case đọc của inventory: còn hàng không (khách, API nội bộ), danh sách tồn / phiếu / kho (admin). */
@ApplicationScoped
public class InventoryQueryService {

    @Inject
    StockItemRepository items;

    @Inject
    WarehouseRepository warehouses;

    @Inject
    InventoryQueries queries;

    @Inject
    ProductCatalogPort catalog;

    /** 404 nếu SKU chưa có dòng tồn kho nào. */
    public StockResponse stock(String sku) {
        List<StockItem> rows = items.findBySku(sku);
        if (rows.isEmpty()) {
            throw BusinessException.notFound("tồn kho của SKU", sku);
        }
        return toStock(sku, rows);
    }

    /** Tồn kho của nhiều SKU một lần; SKU chưa có dòng tồn kho vẫn trả về với available = 0. */
    public List<StockResponse> stocks(Collection<String> requested) {
        LinkedHashSet<String> skus = new LinkedHashSet<>(requested);
        Map<String, List<StockItem>> bySku = items.findBySkus(skus).stream()
                .collect(Collectors.groupingBy(StockItem::sku));
        return skus.stream().map(sku -> toStock(sku, bySku.getOrDefault(sku, List.of()))).toList();
    }

    /** Không ném 404 (dùng sau khi điều chỉnh). */
    public StockResponse stockOrZero(String sku) {
        return toStock(sku, items.findBySku(sku));
    }

    public PageResponse<InventoryView> search(Long warehouseId, boolean lowStock, int page, int size) {
        return queries.search(warehouseId, lowStock, page, size);
    }

    public List<InventoryView> searchAll(Long warehouseId, boolean lowStock, int limit) {
        return queries.searchAll(warehouseId, lowStock, limit);
    }

    public List<InventoryView> lowStock() {
        return queries.lowStock();
    }

    public PageResponse<StockMovementView> movements(String sku, LocalDate from, LocalDate to, int page, int size) {
        return queries.movements(sku, from, to, page, size);
    }

    public List<WarehouseView> warehouses() {
        return queries.warehouses();
    }

    public WarehouseView warehouse(long id) {
        return queries.warehouse(id).orElseThrow(() -> BusinessException.notFound("kho", id));
    }

    public List<Warehouse> activeWarehouses() {
        return warehouses.listActive();
    }

    public Optional<Warehouse> firstActiveWarehouse() {
        return warehouses.listActive().stream().findFirst();
    }

    /** Sản phẩm đã công bố trên catalog theo SKU (kiểm tra file nhập kho). */
    public Map<String, ProductCatalogPort.ProductRef> publishedProducts(Collection<String> skus) {
        return catalog.publishedBySku(skus);
    }

    private static StockResponse toStock(String sku, List<StockItem> rows) {
        int available = rows.stream().mapToInt(StockItem::available).sum();
        return new StockResponse(sku, available, available > 0);
    }
}
