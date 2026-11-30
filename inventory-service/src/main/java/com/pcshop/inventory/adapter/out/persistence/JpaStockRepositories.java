package com.pcshop.inventory.adapter.out.persistence;

import com.pcshop.inventory.application.port.out.MovementRepository;
import com.pcshop.inventory.application.port.out.ReservationRepository;
import com.pcshop.inventory.application.port.out.StockItemRepository;
import com.pcshop.inventory.domain.reservation.StockReservation;
import com.pcshop.inventory.domain.stock.StockItem;
import com.pcshop.inventory.domain.stock.StockMovement;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Aggregate StockItem / StockReservation và sổ biến động trên Hibernate Panache. Use case chạy trong transaction nên
 * entity đã nạp nằm trong persistence context: lưu = chép trạng thái domain vào entity, Hibernate tự UPDATE khi flush
 * (kèm kiểm tra version của inventories).
 */
public final class JpaStockRepositories {

    private JpaStockRepositories() {
    }

    @ApplicationScoped
    public static class StockItems implements StockItemRepository {

        @Inject
        InventoryEntityRepository rows;

        @Override
        public List<StockItem> findBySku(String sku) {
            return rows.findBySku(sku).stream().map(StockItems::toDomain).toList();
        }

        @Override
        public List<StockItem> findBySkus(Collection<String> skus) {
            return rows.findBySkus(skus).stream().map(StockItems::toDomain).toList();
        }

        @Override
        public Optional<StockItem> find(String sku, Long warehouseId) {
            return rows.findBySkuAndWarehouse(sku, warehouseId).map(StockItems::toDomain);
        }

        @Override
        public StockItem save(StockItem item) {
            InventoryEntity e;
            if (item.id() == null) {
                e = new InventoryEntity();
                e.sku = item.sku();
                e.productId = item.productId();
                e.warehouseId = item.warehouseId();
                e.minQuantity = item.minQuantity();
            } else {
                e = rows.findById(item.id());
            }
            e.quantity = item.quantity();
            e.reservedQuantity = item.reserved();
            if (item.id() == null) {
                rows.persist(e);
            }
            return toDomain(e);
        }

        @Override
        public void flush() {
            rows.flush();
        }

        static StockItem toDomain(InventoryEntity e) {
            return StockItem.restore(e.id, e.productId, e.sku, e.warehouseId, e.quantity, e.reservedQuantity,
                    e.minQuantity);
        }
    }

    @ApplicationScoped
    public static class Reservations implements ReservationRepository {

        @Inject
        StockReservationEntityRepository rows;

        @Override
        public boolean existsForOrder(String orderCode) {
            return rows.existsForOrder(orderCode);
        }

        @Override
        public List<StockReservation> findHeld(String orderCode) {
            return rows.findHeld(orderCode).stream()
                    .map(e -> StockReservation.restore(e.id, e.orderCode, e.sku, e.warehouseId, e.quantity,
                            StockReservation.Status.of(e.status), e.expiresAt, e.createdAt, e.updatedAt))
                    .toList();
        }

        @Override
        public void save(StockReservation r) {
            StockReservationEntity e = r.id() == null ? new StockReservationEntity() : rows.findById(r.id());
            e.orderCode = r.orderCode();
            e.sku = r.sku();
            e.warehouseId = r.warehouseId();
            e.quantity = r.quantity();
            e.status = r.status().code();
            e.expiresAt = r.expiresAt();
            e.createdAt = r.createdAt();
            e.updatedAt = r.updatedAt();
            if (r.id() == null) {
                rows.persist(e);
            }
        }
    }

    @ApplicationScoped
    public static class Movements implements MovementRepository {

        @Inject
        StockMovementEntityRepository rows;

        @Override
        public void append(StockMovement m) {
            StockMovementEntity e = new StockMovementEntity();
            e.sku = m.sku();
            e.warehouseId = m.warehouseId();
            e.type = m.type().code();
            e.quantity = m.quantity();
            e.quantityAfter = m.quantityAfter();
            e.referenceType = m.referenceType();
            e.referenceCode = m.referenceCode();
            e.note = m.note();
            e.createdBy = m.createdBy();
            e.createdAt = m.createdAt();
            rows.persist(e);
        }
    }
}
