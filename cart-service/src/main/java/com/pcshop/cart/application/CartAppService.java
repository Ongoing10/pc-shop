package com.pcshop.cart.application;

import com.pcshop.cart.application.port.out.CartStore;
import com.pcshop.cart.application.port.out.ProductCatalogPort;
import com.pcshop.cart.domain.CartRules;
import com.pcshop.cart.domain.CartView;
import com.pcshop.cart.domain.ProductSnapshot;
import com.pcshop.common.webflux.security.CurrentUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.kernel.DomainException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Use case giỏ hàng. Mỗi giỏ một key:
 * <ul>
 *   <li>đã đăng nhập: cart:{userId}, không hết hạn</li>
 *   <li>khách vãng lai: cart:guest:{guestKey} (client tự sinh và gửi qua header X-Guest-Key), TTL 30 ngày</li>
 * </ul>
 * Quy tắc (giới hạn số lượng, gộp giỏ, định giá) nằm ở {@link CartRules}; giá và tồn kho luôn lấy mới khi xem giỏ.
 */
@Service
public class CartAppService {

    private static final Duration GUEST_TTL = Duration.ofDays(30);
    private static final Pattern GUEST_KEY = Pattern.compile("^[A-Za-z0-9-]{16,64}$");

    /** Giỏ đang thao tác: key trong kho và có phải giỏ khách vãng lai không. */
    public record CartKey(String key, boolean guest) {
    }

    private final CartStore store;
    private final ProductCatalogPort catalog;

    public CartAppService(CartStore store, ProductCatalogPort catalog) {
        this.store = store;
        this.catalog = catalog;
    }

    /** Đã đăng nhập thì dùng giỏ tài khoản (bỏ qua X-Guest-Key); chưa đăng nhập thì bắt buộc có X-Guest-Key. */
    public Mono<CartKey> resolve(String guestKey) {
        return CurrentUser.get()
                .map(user -> new CartKey(userKey(user.id().toString()), false))
                .switchIfEmpty(Mono.defer(() -> Mono.just(new CartKey(guestKey(guestKey), true))));
    }

    /**
     * Cộng dồn số lượng (nguyên tử ở kho); vượt giới hạn thì trừ lại và báo lỗi.
     * SKU chưa có trong giỏ phải là sản phẩm đang bán và giỏ chưa đủ số món tối đa.
     */
    public Mono<Integer> add(CartKey cart, String sku, int quantity) {
        return checkNewSku(cart, sku)
                .then(store.increment(cart.key(), sku, quantity))
                .flatMap(total -> {
                    try {
                        CartRules.checkQuantity(total);
                        return Mono.just(total);
                    } catch (DomainException e) {
                        return store.increment(cart.key(), sku, -quantity).then(Mono.<Long>error(e));
                    }
                })
                .flatMap(total -> touch(cart).thenReturn(total.intValue()));
    }

    /** Thêm nhiều món một lần (vd đưa cả cấu hình PC vào giỏ); một món lỗi thì không thêm gì. */
    public Mono<Void> addAll(CartKey cart, Map<String, Integer> lines) {
        BulkErrors errors = BulkErrors.check(lines.keySet());
        return store.items(cart.key()).flatMap(current -> {
            List<CartRules.Violation> violations = new ArrayList<>();
            Map<String, Integer> next = CartRules.addAll(current, lines, violations);
            violations.forEach(v -> errors.add(v.sku(), v.reason()));
            errors.throwIfAny();
            List<String> newSkus = lines.keySet().stream().filter(sku -> !current.containsKey(sku)).toList();
            return checkNewSkus(current.size(), newSkus)
                    .then(store.putAll(cart.key(), next))
                    .then(touch(cart));
        });
    }

    /** Đặt số lượng tuyệt đối; 0 = xóa dòng. SKU mới được kiểm tra như {@link #add}. */
    public Mono<Void> set(CartKey cart, String sku, int quantity) {
        Mono<Void> op = quantity == 0
                ? store.remove(cart.key(), sku)
                : checkNewSku(cart, sku).then(store.put(cart.key(), sku, quantity));
        return op.then(touch(cart));
    }

    public Mono<Void> remove(CartKey cart, String sku) {
        return store.remove(cart.key(), sku);
    }

    public Mono<Void> clear(CartKey cart) {
        return store.delete(cart.key());
    }

    /** Gộp giỏ guest vào giỏ tài khoản rồi xóa giỏ guest. */
    public Mono<Void> merge(String userId, String guestKey) {
        String from = guestKey(guestKey);
        String to = userKey(userId);
        return Mono.zip(store.items(from), store.items(to))
                .flatMap(t -> {
                    Map<String, Integer> merged = CartRules.merge(t.getT2(), t.getT1());
                    return merged.isEmpty() ? Mono.<Void>empty() : store.putAll(to, merged);
                })
                .then(store.delete(from));
    }

    /**
     * Giỏ kèm tên, giá hiện tại, tồn kho và tạm tính. catalog/inventory không phản hồi thì vẫn trả giỏ
     * (thiếu giá/tồn kho) kèm cảnh báo, để người dùng không mất giỏ chỉ vì một service đang tắt.
     */
    public Mono<CartView> view(CartKey cart) {
        return store.items(cart.key()).flatMap(items -> {
            if (items.isEmpty()) {
                return Mono.just(CartView.empty());
            }
            // hai lời gọi chạy song song, có thể ghi cảnh báo từ hai thread
            List<String> warnings = new CopyOnWriteArrayList<>();
            Mono<Map<String, ProductSnapshot>> products = catalog.products(items.keySet())
                    .onErrorResume(e -> {
                        warnings.add("Không lấy được thông tin sản phẩm, giá chưa được cập nhật");
                        return Mono.just(Map.of());
                    });
            Mono<Map<String, Integer>> stock = catalog.stock(items.keySet())
                    .onErrorResume(e -> {
                        warnings.add("Không kiểm tra được tồn kho");
                        return Mono.just(Map.of());
                    });
            return Mono.zip(products, stock).map(t -> CartRules.price(items, t.getT1(), t.getT2(), warnings));
        });
    }

    // ------------------------------------------------------------------

    /** SKU chưa có trong giỏ thì kiểm tra như {@link #checkNewSkus}; đã có thì bỏ qua. */
    private Mono<Void> checkNewSku(CartKey cart, String sku) {
        return store.contains(cart.key(), sku).flatMap(exists -> exists
                ? Mono.<Void>empty()
                : store.size(cart.key()).flatMap(size -> checkNewSkus(size.intValue(), List.of(sku))));
    }

    /**
     * Trước khi đưa SKU mới vào giỏ: số món không vượt giới hạn, sản phẩm tồn tại và đang bán.
     * Một SKU lỗi → 400 với lý do; nhiều SKU → 400 kèm danh sách [{id, reason}] như API hàng loạt.
     */
    private Mono<Void> checkNewSkus(int currentItems, List<String> newSkus) {
        if (newSkus.isEmpty()) {
            return Mono.empty();
        }
        return Mono.fromRunnable(() -> CartRules.checkCapacity(currentItems, newSkus.size()))
                .then(catalog.products(newSkus)
                        .onErrorMap(e -> !(e instanceof BusinessException), e -> new BusinessException(
                                ErrorCode.EXTERNAL_SERVICE_ERROR, "Không kiểm tra được sản phẩm, thử lại sau")))
                .flatMap(products -> {
                    BulkErrors errors = new BulkErrors();
                    for (String sku : newSkus) {
                        String reason = CartRules.rejectNewSku(products.get(sku));
                        if (reason != null && newSkus.size() == 1) {
                            return Mono.error(new BusinessException(ErrorCode.BAD_REQUEST, reason + ": " + sku));
                        }
                        if (reason != null) {
                            errors.add(sku, reason);
                        }
                    }
                    errors.throwIfAny();
                    return Mono.<Void>empty();
                });
    }

    private Mono<Void> touch(CartKey cart) {
        return cart.guest() ? store.expire(cart.key(), GUEST_TTL) : Mono.empty();
    }

    private static String userKey(String userId) {
        return "cart:" + userId;
    }

    private static String guestKey(String guestKey) {
        if (guestKey == null || !GUEST_KEY.matcher(guestKey).matches()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED,
                    "Cần đăng nhập hoặc gửi header X-Guest-Key (16-64 ký tự A-Z, a-z, 0-9, -)");
        }
        return "cart:guest:" + guestKey;
    }
}
