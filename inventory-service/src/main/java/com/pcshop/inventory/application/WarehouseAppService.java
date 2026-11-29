package com.pcshop.inventory.application;

import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.inventory.application.port.out.InventoryQueries;
import com.pcshop.inventory.application.port.out.WarehouseRepository;
import com.pcshop.inventory.application.view.WarehouseView;
import com.pcshop.inventory.domain.warehouse.Warehouse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;

/** Use case quản trị kho. Không xóa: bảng có is_active nên "xóa" = tắt. */
@ApplicationScoped
public class WarehouseAppService {

    @Inject
    WarehouseRepository warehouses;

    @Inject
    InventoryQueries queries;

    @Transactional
    public WarehouseView create(String code, String name, String address) {
        if (warehouses.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã kho đã tồn tại: " + code);
        }
        return view(warehouses.save(Warehouse.open(code, name, address)));
    }

    @Transactional
    public WarehouseView update(long id, String name, String address) {
        Warehouse w = find(id);
        w.rename(name, address);
        return view(warehouses.save(w));
    }

    @Transactional
    public WarehouseView setActive(long id, boolean active) {
        Warehouse w = find(id);
        toggle(w, active);
        return view(warehouses.save(w));
    }

    /** Ngừng/mở nhiều kho trong một transaction; id nào không tồn tại thì không đổi gì. */
    @Transactional
    public List<WarehouseView> setActiveAll(List<Long> ids, boolean active) {
        BulkErrors errors = BulkErrors.check(ids);
        List<Warehouse> found = warehouses.findAllById(ids);
        ids.stream().filter(id -> found.stream().noneMatch(w -> w.id().equals(id)))
                .forEach(id -> errors.add(id, "Không tìm thấy kho"));
        errors.throwIfAny();
        found.forEach(w -> {
            toggle(w, active);
            warehouses.save(w);
        });
        warehouses.flush();
        return queries.warehousesByIds(found.stream().map(Warehouse::id).toList());
    }

    private Warehouse find(long id) {
        return warehouses.findById(id).orElseThrow(() -> BusinessException.notFound("kho", id));
    }

    /** Đọc lại sau khi ghi để view có cột audit mới. */
    private WarehouseView view(Warehouse saved) {
        warehouses.flush();
        return queries.warehouse(saved.id()).orElseThrow();
    }

    private static void toggle(Warehouse w, boolean active) {
        if (active) {
            w.activate();
        } else {
            w.deactivate();
        }
    }
}
