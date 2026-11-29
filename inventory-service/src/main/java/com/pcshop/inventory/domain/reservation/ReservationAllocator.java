package com.pcshop.inventory.domain.reservation;

import com.pcshop.inventory.domain.stock.StockItem;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Domain service chia số lượng cần của một đơn vào các kho: "đủ hết hoặc không giữ gì".
 * Mỗi SKU lấy từ kho còn nhiều hàng có thể bán nhất trước, một SKU có thể chia nhiều kho.
 */
public final class ReservationAllocator {

    private ReservationAllocator() {
    }

    /**
     * Giữ hàng trên các dòng tồn (thay đổi {@code reserved} của chúng) và trả các bản ghi giữ hàng mới.
     *
     * @param need  số lượng cần theo SKU (các dòng đơn cùng SKU đã gộp), theo thứ tự trong đơn
     * @param stock dòng tồn ở các kho ĐANG HOẠT ĐỘNG, theo SKU
     * @throws InsufficientStockException SKU đầu tiên thiếu hàng; bên gọi phải rollback những gì đã giữ
     */
    public static List<StockReservation> allocate(String orderCode, Map<String, Integer> need,
                                                  Map<String, List<StockItem>> stock, LocalDateTime now) {
        List<StockReservation> holds = new ArrayList<>();
        need.forEach((sku, wanted) -> {
            List<StockItem> candidates = stock.getOrDefault(sku, List.of()).stream()
                    .filter(item -> item.available() > 0)
                    .sorted(Comparator.comparingInt(StockItem::available).reversed())
                    .toList();
            int remaining = wanted;
            for (StockItem item : candidates) {
                int take = Math.min(item.available(), remaining);
                item.reserve(take);
                holds.add(StockReservation.hold(orderCode, sku, item.warehouseId(), take, now));
                remaining -= take;
                if (remaining == 0) {
                    break;
                }
            }
            if (remaining > 0) {
                throw new InsufficientStockException(sku, "cần " + wanted + ", còn " + (wanted - remaining));
            }
        });
        return holds;
    }
}
