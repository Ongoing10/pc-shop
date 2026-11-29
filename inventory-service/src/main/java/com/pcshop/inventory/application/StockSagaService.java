package com.pcshop.inventory.application;

import com.pcshop.inventory.application.port.out.ReservationRepository;
import com.pcshop.inventory.application.port.out.SagaMessaging;
import com.pcshop.inventory.application.port.out.StockItemRepository;
import com.pcshop.inventory.application.port.out.MovementRepository;
import com.pcshop.inventory.application.port.out.UnitOfWork;
import com.pcshop.inventory.application.port.out.WarehouseRepository;
import com.pcshop.inventory.domain.reservation.InsufficientStockException;
import com.pcshop.inventory.domain.reservation.ReservationAllocator;
import com.pcshop.inventory.domain.reservation.StockReservation;
import com.pcshop.inventory.domain.stock.StockItem;
import com.pcshop.inventory.domain.warehouse.Warehouse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Bước của inventory trong Saga đặt hàng:
 * <ul>
 *   <li>Đơn mới → giữ hàng ({@link ReservationAllocator}: đủ hết hoặc không giữ gì). Đủ → stock.reserved;
 *       thiếu → không giữ gì, stock.reserve-failed.</li>
 *   <li>Đơn hủy → nhả hàng đang giữ (RELEASED).</li>
 *   <li>Đơn bắt đầu giao → trừ hẳn khỏi kho, phiếu xuất bán.</li>
 * </ul>
 * Mỗi event một transaction, ghi kèm processed_events (chống xử lý trùng) và outbox (event trả lời).
 * Ba topic chạy song song nên có thể đụng cùng dòng tồn kho: xung đột version thì làm lại cả event.
 */
@ApplicationScoped
public class StockSagaService {

    private static final Logger LOG = Logger.getLogger(StockSagaService.class);

    /** Một dòng đơn cần giữ hàng. */
    public record Line(String sku, int quantity) {
    }

    @Inject
    StockItemRepository items;

    @Inject
    WarehouseRepository warehouses;

    @Inject
    ReservationRepository reservations;

    @Inject
    MovementRepository movements;

    @Inject
    SagaMessaging messaging;

    @Inject
    UnitOfWork unitOfWork;

    public void reserve(UUID eventId, String orderCode, List<Line> lines) {
        try {
            unitOfWork.runWithRetry(() -> {
                if (messaging.alreadyProcessed(eventId)) {
                    return;
                }
                // Event cùng đơn được phát lại với eventId khác: hàng đã giữ rồi thì chỉ trả lời lại
                if (!reservations.existsForOrder(orderCode)) {
                    hold(orderCode, lines);
                }
                messaging.markProcessed(eventId);
                messaging.stockReserved(orderCode);
            });
        } catch (RuntimeException e) {
            InsufficientStockException shortage = shortage(e);
            if (shortage == null) {
                throw e;
            }
            LOG.infof("Đơn %s không đủ hàng: %s", orderCode, shortage.getMessage());
            unitOfWork.runInNewTransaction(() -> {
                if (messaging.alreadyProcessed(eventId)) {
                    return;
                }
                messaging.markProcessed(eventId);
                messaging.stockReserveFailed(orderCode, shortage.sku(), shortage.getMessage());
            });
        }
    }

    /** Transaction manager có thể bọc lỗi lại: tìm trong chuỗi cause. */
    private static InsufficientStockException shortage(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InsufficientStockException s) {
                return s;
            }
        }
        return null;
    }

    public void release(UUID eventId, String orderCode) {
        unitOfWork.runWithRetry(() -> {
            if (messaging.alreadyProcessed(eventId)) {
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            for (StockReservation r : reservations.findHeld(orderCode)) {
                StockItem item = itemOf(r);
                item.release(r.quantity());
                r.release(now);
                items.save(item);
                reservations.save(r);
            }
            messaging.markProcessed(eventId);
        });
    }

    public void ship(UUID eventId, String orderCode) {
        unitOfWork.runWithRetry(() -> {
            if (messaging.alreadyProcessed(eventId)) {
                return;
            }
            List<StockReservation> held = reservations.findHeld(orderCode);
            if (held.isEmpty()) {
                // Đơn tạo trước khi có Saga (seed) hoặc đã xử lý: không có gì để trừ
                LOG.infof("Đơn %s bắt đầu giao nhưng không có hàng đang giữ", orderCode);
            }
            LocalDateTime now = LocalDateTime.now();
            for (StockReservation r : held) {
                StockItem item = itemOf(r);
                movements.append(item.ship(r.quantity(), orderCode, now));
                r.confirm(now);
                items.save(item);
                reservations.save(r);
            }
            messaging.markProcessed(eventId);
        });
    }

    /** Ném InsufficientStockException khi thiếu: transaction rollback, không giữ gì. */
    private void hold(String orderCode, List<Line> lines) {
        Map<String, Integer> need = new LinkedHashMap<>();
        lines.forEach(l -> need.merge(l.sku(), l.quantity(), Integer::sum));
        Set<Long> active = warehouses.listActive().stream().map(Warehouse::id).collect(Collectors.toSet());
        Map<String, List<StockItem>> stock = items.findBySkus(need.keySet()).stream()
                .filter(item -> active.contains(item.warehouseId()))
                .collect(Collectors.groupingBy(StockItem::sku));

        List<StockReservation> holds = ReservationAllocator.allocate(orderCode, need, stock, LocalDateTime.now());
        stock.values().forEach(list -> list.forEach(items::save));
        holds.forEach(reservations::save);
    }

    private StockItem itemOf(StockReservation r) {
        return items.find(r.sku(), r.warehouseId())
                .orElseThrow(() -> new IllegalStateException("Mất dòng tồn kho " + r.sku() + " @ kho " + r.warehouseId()));
    }
}
