package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.CategoryRepository;
import com.pcshop.catalog.application.port.out.PcBuildRepository;
import com.pcshop.catalog.application.port.out.ProductRepository;
import com.pcshop.catalog.application.view.CatalogViews.PcBuildView;
import com.pcshop.catalog.domain.build.PcBuild;
import com.pcshop.catalog.domain.category.Category;
import com.pcshop.catalog.domain.compatibility.CompatibilityReport;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Use case PC Builder: lưu cấu hình kèm giá tại thời điểm lưu và kết quả của rule engine tương thích.
 * TODO: khách vãng lai lưu cấu hình (guest_key) khi làm giỏ hàng guest ở frontend.
 */
@ApplicationScoped
public class PcBuildService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Một dòng linh kiện của form PC Builder. */
    public record Line(String sku, int quantity) {
    }

    /** Nội dung form PC Builder. */
    public record BuildInput(String name, String purpose, BigDecimal budget, List<Line> items, Boolean isPublic) {
    }

    @Inject
    PcBuildRepository builds;

    @Inject
    ProductRepository products;

    @Inject
    CategoryRepository categories;

    @Inject
    CompatibilityService compatibility;

    public List<PcBuildView> mine(AuthUser user) {
        return builds.listByUser(user.id().toString()).stream().map(PcBuildView::of).toList();
    }

    /** {@code viewer} rỗng = khách vãng lai. */
    public PcBuildView view(String code, AuthUser viewer) {
        PcBuild build = find(code);
        boolean allowed = build.isVisibleTo(viewer == null ? null : viewer.id().toString(),
                viewer != null && viewer.isStaff());
        if (!allowed) {
            throw BusinessException.forbidden("Cấu hình này không được chia sẻ công khai");
        }
        return PcBuildView.of(build);
    }

    public PcBuildView create(AuthUser user, BuildInput input) {
        PcBuild build = PcBuild.start(newCode(), user.id().toString(), Instant.now());
        assemble(build, input);
        return PcBuildView.of(builds.insert(build));
    }

    public PcBuildView update(AuthUser user, String code, BuildInput input) {
        PcBuild build = find(code);
        build.requireOwner(user.id().toString());
        assemble(build, input);
        builds.update(build);
        return PcBuildView.of(build);
    }

    public void delete(AuthUser user, String code) {
        PcBuild build = find(code);
        build.requireOwner(user.id().toString());
        builds.delete(build);
    }

    /** Xóa thật nhiều cấu hình của chính mình; một mã không tồn tại hoặc của người khác thì không xóa gì. */
    public long deleteAll(AuthUser user, List<String> codes) {
        String userId = user.id().toString();
        BulkErrors errors = BulkErrors.check(codes);
        List<PcBuild> found = builds.findByCodes(codes);
        errors.missing(codes, found.stream().map(PcBuild::code).toList(), "Không tìm thấy");
        found.stream().filter(b -> !b.isOwnedBy(userId))
                .forEach(b -> errors.add(b.code(), "Đây không phải cấu hình của bạn"));
        errors.throwIfAny();
        return builds.deleteOwned(codes, userId);
    }

    /** Chụp giá hiện tại và chạy rule engine (SKU lặp theo số lượng để tính đúng tổng công suất). */
    private void assemble(PcBuild build, BuildInput input) {
        Map<String, Product> bySku = products.findBySkus(input.items().stream().map(Line::sku).toList()).stream()
                .filter(Product::isActive)
                .collect(Collectors.toMap(Product::sku, Function.identity()));
        Map<String, String> slotByCategory = categories.listAll().stream()
                .filter(c -> c.pcSlot() != null)
                .collect(Collectors.toMap(Category::code, Category::pcSlot));

        List<PcBuild.Item> items = new ArrayList<>();
        List<String> expandedSkus = new ArrayList<>();
        for (Line line : input.items()) {
            Product p = bySku.get(line.sku());
            if (p == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Sản phẩm không tồn tại hoặc ngừng bán: " + line.sku());
            }
            items.add(new PcBuild.Item(slotByCategory.getOrDefault(p.categoryCode(), p.categoryCode()), p.id(),
                    p.sku(), p.name(), line.quantity(), p.price()));
            for (int i = 0; i < line.quantity(); i++) {
                expandedSkus.add(p.sku());
            }
        }
        CompatibilityReport report = compatibility.check(expandedSkus);
        build.assemble(input.name(), input.purpose(), input.budget(), Boolean.TRUE.equals(input.isPublic()), items,
                report, Instant.now());
    }

    private PcBuild find(String code) {
        return builds.findByCode(code).orElseThrow(() -> BusinessException.notFound("cấu hình", code));
    }

    private String newCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder sb = new StringBuilder("PC");
            for (int i = 0; i < 8; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            if (builds.findByCode(sb.toString()).isEmpty()) {
                return sb.toString();
            }
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Không sinh được mã cấu hình, thử lại");
    }
}
