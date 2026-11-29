package com.pcshop.cart.domain;

import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quy tắc giỏ hàng, kiểm tra thẳng trên domain (không cần Redis, catalog). */
class CartRulesTest {

    private static ProductSnapshot product(String sku, long price, boolean onSale) {
        return new ProductSnapshot("id-" + sku, sku, sku, sku, "CPU", BigDecimal.valueOf(price), null, onSale, 36);
    }

    @Test
    void quantityAndCapacityLimits() {
        assertThatThrownBy(() -> CartRules.checkQuantity(100)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> CartRules.checkCapacity(CartRules.MAX_ITEMS, 1)).isInstanceOf(DomainException.class);
        CartRules.checkQuantity(99);
        CartRules.checkCapacity(CartRules.MAX_ITEMS - 1, 1);
    }

    @Test
    void bulkAddReportsEverySkuOverLimit() {
        List<CartRules.Violation> violations = new ArrayList<>();
        Map<String, Integer> next = CartRules.addAll(Map.of("A", 98), Map.of("A", 5, "B", 1), violations);
        assertThat(violations).extracting(CartRules.Violation::sku).containsExactly("A");
        assertThat(next).containsEntry("B", 1);
    }

    @Test
    void mergeCapsQuantityAndKeepsTargetFirst() {
        Map<String, Integer> target = new LinkedHashMap<>(Map.of("A", 60));
        Map<String, Integer> merged = CartRules.merge(target, Map.of("A", 60, "B", 2));
        assertThat(merged).containsEntry("A", 99).containsEntry("B", 2);
    }

    @Test
    void priceSkipsUnpurchasableLinesInSubtotal() {
        Map<String, Integer> items = new LinkedHashMap<>();
        items.put("A", 2);
        items.put("B", 1);
        items.put("C", 5);
        CartView view = CartRules.price(items,
                Map.of("A", product("A", 100, true), "B", product("B", 50, false), "C", product("C", 10, true)),
                Map.of("A", 10, "B", 10, "C", 3), List.of());

        assertThat(view.subtotal()).isEqualByComparingTo("200");
        assertThat(view.totalQuantity()).isEqualTo(8);
        assertThat(view.items()).extracting(CartView.Line::message)
                .containsExactly(null, "Sản phẩm đã ngừng bán", "Chỉ còn 3 sản phẩm");
        assertThat(view.warnings()).hasSize(1);
    }

    /** inventory không phản hồi: không kết luận hết hàng. */
    @Test
    void unknownStockDoesNotBlockPurchase() {
        CartView view = CartRules.price(Map.of("A", 2), Map.of("A", product("A", 100, true)), Map.of(),
                List.of("Không kiểm tra được tồn kho"));
        assertThat(view.items().get(0).purchasable()).isTrue();
        assertThat(view.warnings()).containsExactly("Không kiểm tra được tồn kho");
    }
}
