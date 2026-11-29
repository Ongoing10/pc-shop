package com.pcshop.cart.domain;

import com.pcshop.kernel.DomainException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Quy tắc của giỏ hàng (domain service). Giỏ = SKU → số lượng; trạng thái lưu ở kho ngoài (Redis) bằng các lệnh
 * nguyên tử, nên quy tắc viết thành hàm thuần trên dữ liệu giỏ thay vì một aggregate nạp / lưu cả giỏ.
 */
public final class CartRules {

    public static final int MAX_QUANTITY_PER_ITEM = 99;
    /** Số SKU khác nhau tối đa trong một giỏ (≤ 100 để xem giỏ chỉ cần một lần gọi batch của catalog/inventory). */
    public static final int MAX_ITEMS = 50;

    /** Lỗi của một SKU (API hàng loạt gom lại thành danh sách). */
    public record Violation(String sku, String reason) {
    }

    private CartRules() {
    }

    /** Tổng sau khi cộng không được vượt giới hạn mỗi sản phẩm. */
    public static void checkQuantity(long total) {
        if (total > MAX_QUANTITY_PER_ITEM) {
            throw DomainException.rule("Mỗi sản phẩm tối đa " + MAX_QUANTITY_PER_ITEM + " chiếc");
        }
    }

    /** Thêm {@code newSkus} SKU mới vào giỏ đang có {@code currentItems} SKU. */
    public static void checkCapacity(int currentItems, int newSkus) {
        if (currentItems + newSkus > MAX_ITEMS) {
            throw DomainException.rule("Giỏ hàng tối đa " + MAX_ITEMS + " sản phẩm khác nhau");
        }
    }

    /** Lý do SKU mới không được đưa vào giỏ; null = được. */
    public static String rejectNewSku(ProductSnapshot product) {
        if (product == null) {
            return "Sản phẩm không tồn tại";
        }
        return product.onSale() ? null : "Sản phẩm đã ngừng bán";
    }

    /** Cộng dồn nhiều món vào giỏ; trả số lượng mới, hoặc lỗi từng SKU vượt giới hạn. */
    public static Map<String, Integer> addAll(Map<String, Integer> current, Map<String, Integer> lines,
                                              List<Violation> violations) {
        Map<String, Integer> next = new LinkedHashMap<>();
        lines.forEach((sku, quantity) -> {
            int had = current.getOrDefault(sku, 0);
            int total = had + quantity;
            if (total > MAX_QUANTITY_PER_ITEM) {
                violations.add(new Violation(sku, "Mỗi sản phẩm tối đa " + MAX_QUANTITY_PER_ITEM
                        + " chiếc (giỏ đang có " + had + ")"));
            }
            next.put(sku, total);
        });
        return next;
    }

    /**
     * Gộp giỏ khách vãng lai vào giỏ tài khoản: cộng dồn (tối đa 99/sản phẩm); giỏ đích đã đủ {@link #MAX_ITEMS}
     * món thì bỏ qua các SKU mới.
     */
    public static Map<String, Integer> merge(Map<String, Integer> target, Map<String, Integer> guest) {
        Map<String, Integer> merged = new LinkedHashMap<>(target);
        guest.forEach((sku, quantity) -> {
            if (merged.containsKey(sku) || merged.size() < MAX_ITEMS) {
                merged.merge(sku, quantity, (a, b) -> Math.min(a + b, MAX_QUANTITY_PER_ITEM));
            }
        });
        return merged;
    }

    /**
     * Định giá giỏ: giá hiện tại, tồn kho, dòng nào mua được. {@code products} rỗng = catalog không phản hồi,
     * {@code stock} rỗng = inventory không phản hồi (khi đó không kết luận hết hàng).
     *
     * @param warnings cảnh báo đã có (vd service không phản hồi), thêm cảnh báo của giỏ vào cuối
     */
    public static CartView price(Map<String, Integer> items, Map<String, ProductSnapshot> products,
                                 Map<String, Integer> stock, List<String> warnings) {
        List<CartView.Line> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int totalQuantity = 0;
        boolean stockKnown = !stock.isEmpty();
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            String sku = e.getKey();
            int qty = e.getValue();
            ProductSnapshot p = products.get(sku);
            Integer available = stock.get(sku);

            String message = null;
            boolean purchasable = true;
            if (p == null) {
                purchasable = false;
                message = products.isEmpty() ? null : "Sản phẩm không còn tồn tại";
            } else if (!p.onSale()) {
                purchasable = false;
                message = "Sản phẩm đã ngừng bán";
            } else if (stockKnown && (available == null || available <= 0)) {
                purchasable = false;
                message = "Hết hàng";
            } else if (stockKnown && available < qty) {
                purchasable = false;
                message = "Chỉ còn " + available + " sản phẩm";
            }

            BigDecimal unitPrice = p == null ? null : p.price();
            BigDecimal lineTotal = unitPrice == null ? null : unitPrice.multiply(BigDecimal.valueOf(qty));
            if (purchasable && lineTotal != null) {
                subtotal = subtotal.add(lineTotal);
            }
            totalQuantity += qty;
            lines.add(new CartView.Line(sku, qty, p == null ? null : p.productId(), p == null ? null : p.name(),
                    p == null ? null : p.slug(), p == null ? null : p.imageUrl(),
                    p == null ? null : p.categoryCode(), unitPrice, lineTotal, available, purchasable, message,
                    p == null ? null : p.warrantyMonths()));
        }
        List<String> allWarnings = new ArrayList<>(warnings);
        if (lines.stream().anyMatch(l -> !l.purchasable() && l.message() != null)) {
            allWarnings.add("Một số sản phẩm trong giỏ không thể đặt mua, tạm tính chưa bao gồm các sản phẩm này");
        }
        return new CartView(lines, totalQuantity, subtotal, List.copyOf(allWarnings));
    }
}
