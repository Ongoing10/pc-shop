package com.pcshop.inventory.domain;

import com.pcshop.inventory.domain.reservation.InsufficientStockException;
import com.pcshop.inventory.domain.reservation.ReservationAllocator;
import com.pcshop.inventory.domain.reservation.StockReservation;
import com.pcshop.inventory.domain.stock.StockItem;
import com.pcshop.inventory.domain.stock.StockMovement;
import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quy tắc giữ hàng và biến động kho, kiểm tra thẳng trên domain (không cần DB, Kafka). */
class ReservationAllocatorTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 10, 0);

    private static StockItem item(long warehouse, int quantity, int reserved) {
        return StockItem.restore(warehouse, "", "CPU-1", warehouse, quantity, reserved, 2);
    }

    @Test
    void takesFromWarehouseWithMostAvailableFirstAndSplits() {
        StockItem small = item(1, 3, 0);
        StockItem big = item(2, 10, 5);   // còn 5
        Map<String, Integer> need = new LinkedHashMap<>(Map.of("CPU-1", 7));

        List<StockReservation> holds = ReservationAllocator.allocate("DH1", need,
                Map.of("CPU-1", List.of(small, big)), NOW);

        assertThat(holds).extracting(StockReservation::warehouseId, StockReservation::quantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2L, 5), org.assertj.core.groups.Tuple.tuple(1L, 2));
        assertThat(big.available()).isZero();
        assertThat(small.available()).isEqualTo(1);
    }

    @Test
    void shortageNamesTheSku() {
        assertThatThrownBy(() -> ReservationAllocator.allocate("DH1", Map.of("CPU-1", 4),
                Map.of("CPU-1", List.of(item(1, 3, 0))), NOW))
                .isInstanceOfSatisfying(InsufficientStockException.class, e -> {
                    assertThat(e.sku()).isEqualTo("CPU-1");
                    assertThat(e.getMessage()).isEqualTo("cần 4, còn 3");
                });
    }

    @Test
    void shippingRemovesReservedStockAndRecordsSale() {
        StockItem item = item(1, 10, 4);

        StockMovement m = item.ship(4, "DH1", NOW);

        assertThat(item.quantity()).isEqualTo(6);
        assertThat(item.reserved()).isZero();
        assertThat(m.quantity()).isEqualTo(-4);
        assertThat(m.quantityAfter()).isEqualTo(6);
    }

    @Test
    void cannotAdjustBelowReserved() {
        assertThatThrownBy(() -> item(1, 10, 8).adjust(-3, null, null, NOW)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> item(1, 10, 0).adjust(0, null, null, NOW)).isInstanceOf(DomainException.class);
        assertThat(item(1, 10, 8).adjust(-2, null, null, NOW).quantityAfter()).isEqualTo(8);
    }

    @Test
    void reservationClosesOnlyOnce() {
        StockReservation r = StockReservation.restore(1L, "DH1", "CPU-1", 1L, 2, StockReservation.Status.HOLD,
                null, NOW, NOW);
        r.release(NOW);
        assertThat(r.status()).isEqualTo(StockReservation.Status.RELEASED);
        assertThatThrownBy(() -> r.confirm(NOW)).isInstanceOf(IllegalStateException.class);
    }
}
