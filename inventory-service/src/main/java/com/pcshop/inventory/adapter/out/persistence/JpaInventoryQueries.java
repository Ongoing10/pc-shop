package com.pcshop.inventory.adapter.out.persistence;

import com.pcshop.contracts.PageResponse;
import com.pcshop.inventory.application.port.out.InventoryQueries;
import com.pcshop.inventory.application.view.InventoryView;
import com.pcshop.inventory.application.view.StockMovementView;
import com.pcshop.inventory.application.view.WarehouseView;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Read model kho: đọc entity ra view cho API. */
@ApplicationScoped
public class JpaInventoryQueries implements InventoryQueries {

    @Inject
    InventoryEntityRepository inventories;

    @Inject
    WarehouseEntityRepository warehouses;

    @Inject
    StockMovementEntityRepository movements;

    @Override
    public PageResponse<InventoryView> search(Long warehouseId, boolean lowStock, int page, int size) {
        return page(inventories.search(warehouseId, lowStock), page, size, JpaInventoryQueries::view);
    }

    @Override
    public List<InventoryView> searchAll(Long warehouseId, boolean lowStock, int limit) {
        return inventories.search(warehouseId, lowStock).range(0, limit).list().stream()
                .map(JpaInventoryQueries::view).toList();
    }

    @Override
    public List<InventoryView> lowStock() {
        return inventories.lowStock().stream().map(JpaInventoryQueries::view).toList();
    }

    @Override
    public List<InventoryView> byIds(Collection<Long> ids) {
        return inventories.list("id in ?1", ids).stream().map(JpaInventoryQueries::view).toList();
    }

    @Override
    public PageResponse<StockMovementView> movements(String sku, LocalDate from, LocalDate to, int page, int size) {
        return page(movements.search(sku, from, to), page, size, JpaInventoryQueries::view);
    }

    @Override
    public List<WarehouseView> warehouses() {
        return warehouses.listAllByCode().stream().map(JpaInventoryQueries::view).toList();
    }

    @Override
    public Optional<WarehouseView> warehouse(Long id) {
        return warehouses.findByIdOptional(id).map(JpaInventoryQueries::view);
    }

    @Override
    public List<WarehouseView> warehousesByIds(Collection<Long> ids) {
        return warehouses.list("id in ?1", Sort.ascending("id"), ids).stream().map(JpaInventoryQueries::view).toList();
    }

    private static <E, V> PageResponse<V> page(PanacheQuery<E> query, int page, int size, Function<E, V> mapper) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        List<V> content = query.page(Page.of(safePage, safeSize)).list().stream().map(mapper).toList();
        return PageResponse.of(content, safePage, safeSize, query.count());
    }

    static InventoryView view(InventoryEntity e) {
        return new InventoryView(e.createdBy, e.createdAt, e.updatedBy, e.updatedAt, e.id, e.productId, e.sku,
                e.warehouseId, e.quantity, e.reservedQuantity, e.minQuantity, e.version);
    }

    static WarehouseView view(WarehouseEntity e) {
        return new WarehouseView(e.createdBy, e.createdAt, e.updatedBy, e.updatedAt, e.id, e.code, e.name, e.address,
                e.isActive);
    }

    static StockMovementView view(StockMovementEntity e) {
        return new StockMovementView(e.id, e.sku, e.warehouseId, e.type, e.quantity, e.quantityAfter,
                e.referenceType, e.referenceCode, e.note, e.createdBy, e.createdAt);
    }
}
