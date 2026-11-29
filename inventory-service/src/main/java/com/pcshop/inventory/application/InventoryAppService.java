package com.pcshop.inventory.application;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.inventory.application.port.out.InventoryQueries;
import com.pcshop.inventory.application.port.out.MovementRepository;
import com.pcshop.inventory.application.port.out.StockItemRepository;
import com.pcshop.inventory.application.port.out.WarehouseRepository;
import com.pcshop.inventory.application.view.InventoryView;
import com.pcshop.inventory.domain.stock.StockItem;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Use case đổi số lượng tồn kho của nhân viên: nhập kho, điều chỉnh. Mọi thay đổi ghi một phiếu biến động
 * trong cùng transaction. Quyền inventory:write kiểm tra ở resource (adapter web), truyền {@link AuthUser} vào.
 */
@ApplicationScoped
public class InventoryAppService {

    /** Một dòng nhập kho, mỗi dòng có kho và ghi chú riêng. */
    public record StockLine(Long warehouseId, String sku, String productId, int quantity, String note) {
    }

    /** {@code createdRows}: số dòng tồn kho (SKU + kho) mới được tạo. */
    public record StockImportResult(int createdRows, List<InventoryView> inventories) {
    }

    @Inject
    StockItemRepository items;

    @Inject
    WarehouseRepository warehouses;

    @Inject
    MovementRepository movements;

    @Inject
    InventoryQueries queries;

    /**
     * Nhập kho nhiều dòng, mỗi dòng một kho, trong MỘT transaction: lỗi ở dòng nào thì không ghi gì.
     * SKU chưa có dòng tồn kho ở kho đó thì tạo mới. Flush ngay để xung đột version bật ra ở đây.
     */
    @Transactional
    public StockImportResult importStock(AuthUser user, String referenceCode, List<StockLine> lines) {
        Set<Long> warehouseIds = new LinkedHashSet<>();
        lines.forEach(l -> warehouseIds.add(l.warehouseId()));
        warehouseIds.forEach(id -> warehouses.findById(id)
                .orElseThrow(() -> BusinessException.notFound("kho", id))
                .requireActive());

        LocalDateTime now = LocalDateTime.now();
        List<Long> ids = new ArrayList<>();
        int created = 0;
        for (StockLine line : lines) {
            StockItem item = items.find(line.sku(), line.warehouseId()).orElse(null);
            if (item == null) {
                item = items.save(StockItem.open(line.sku(), line.productId(), line.warehouseId()));
                created++;
            }
            movements.append(item.receive(line.quantity(), referenceCode, line.note(), user.id(), now));
            ids.add(items.save(item).id());
        }
        items.flush();
        List<InventoryView> saved = queries.byIds(ids);
        // cùng thứ tự với các dòng nhập (một dòng tồn có thể xuất hiện ở nhiều dòng phiếu JSON)
        List<InventoryView> ordered = ids.stream()
                .map(id -> saved.stream().filter(v -> v.id().equals(id)).findFirst().orElseThrow())
                .toList();
        return new StockImportResult(created, ordered);
    }

    /** Điều chỉnh tăng/giảm một dòng tồn kho (kiểm kê, hàng hỏng...). */
    @Transactional
    public void adjust(AuthUser user, String sku, Long warehouseId, int delta, String note) {
        if (warehouseId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Thiếu warehouseId");
        }
        StockItem item = items.find(sku, warehouseId)
                .orElseThrow(() -> BusinessException.notFound("tồn kho", sku + " @ kho " + warehouseId));
        movements.append(item.adjust(delta, note, user.id(), LocalDateTime.now()));
        items.save(item);
    }
}
