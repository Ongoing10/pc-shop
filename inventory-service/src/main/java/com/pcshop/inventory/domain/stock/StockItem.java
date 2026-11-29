package com.pcshop.inventory.domain.stock;

import com.pcshop.kernel.DomainException;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Aggregate tồn kho của một SKU ở một kho. Bất biến: 0 ≤ reserved ≤ quantity; có thể bán = quantity − reserved.
 * Mọi thay đổi số lượng trả về một {@link StockMovement} để application ghi phiếu cùng transaction
 * (giữ / nhả hàng không phải biến động kho nên không sinh phiếu).
 */
public final class StockItem {

    private final Long id;
    private final String productId;
    private final String sku;
    private final Long warehouseId;
    private int quantity;
    private int reserved;
    private final int minQuantity;

    private StockItem(Long id, String productId, String sku, Long warehouseId, int quantity, int reserved,
                      int minQuantity) {
        this.id = id;
        this.productId = productId;
        this.sku = sku;
        this.warehouseId = warehouseId;
        this.quantity = quantity;
        this.reserved = reserved;
        this.minQuantity = minQuantity;
    }

    /** Dòng tồn mới (SKU chưa từng có ở kho này), số lượng 0. product_id là tham chiếu logic, có thể rỗng. */
    public static StockItem open(String sku, String productId, Long warehouseId) {
        return new StockItem(null, productId == null ? "" : productId, sku, warehouseId, 0, 0, 0);
    }

    public static StockItem restore(Long id, String productId, String sku, Long warehouseId, int quantity,
                                    int reserved, int minQuantity) {
        return new StockItem(id, productId, sku, warehouseId, quantity, reserved, minQuantity);
    }

    public int available() {
        return quantity - reserved;
    }

    /** Giữ hàng cho một đơn (Saga). */
    public void reserve(int qty) {
        if (qty <= 0 || qty > available()) {
            throw DomainException.rule("Không giữ được " + qty + " " + sku + " ở kho " + warehouseId
                    + " (còn " + available() + ")");
        }
        reserved += qty;
    }

    /** Đơn hủy: nhả số đã giữ. */
    public void release(int qty) {
        reserved = Math.max(0, reserved - qty);
    }

    /** Đơn bắt đầu giao: trừ hẳn số đã giữ khỏi kho (phiếu xuất bán). */
    public StockMovement ship(int qty, String orderCode, LocalDateTime now) {
        quantity -= qty;
        reserved = Math.max(0, reserved - qty);
        return movement(MovementType.SALE, -qty, "ORDER", orderCode, "Xuất bán", null, now);
    }

    /** Nhập kho. */
    public StockMovement receive(int qty, String referenceCode, String note, UUID by, LocalDateTime now) {
        if (qty <= 0) {
            throw DomainException.rule("Số lượng nhập phải lớn hơn 0");
        }
        quantity += qty;
        return movement(MovementType.IMPORT, qty, "IMPORT", referenceCode, note, by, now);
    }

    /** Điều chỉnh tăng/giảm (kiểm kê, hàng hỏng...); không được giảm dưới số đang giữ cho đơn. */
    public StockMovement adjust(int delta, String note, UUID by, LocalDateTime now) {
        if (delta == 0) {
            throw DomainException.rule("delta phải khác 0");
        }
        if (quantity + delta < reserved) {
            throw DomainException.rule("Không thể giảm dưới số lượng đang được giữ");
        }
        quantity += delta;
        return movement(MovementType.ADJUST, delta, "ADJUST", null, note, by, now);
    }

    private StockMovement movement(MovementType type, int qty, String referenceType, String referenceCode,
                                   String note, UUID by, LocalDateTime now) {
        return new StockMovement(sku, warehouseId, type, qty, quantity, referenceType, referenceCode, note, by, now);
    }

    public Long id() { return id; }
    public String productId() { return productId; }
    public String sku() { return sku; }
    public Long warehouseId() { return warehouseId; }
    public int quantity() { return quantity; }
    public int reserved() { return reserved; }
    public int minQuantity() { return minQuantity; }
}
