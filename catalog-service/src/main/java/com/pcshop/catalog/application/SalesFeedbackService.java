package com.pcshop.catalog.application;

import com.pcshop.catalog.application.port.out.ProcessedEvents;
import com.pcshop.catalog.application.port.out.ProductRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Số liệu context khác gửi về sản phẩm: số đã bán (ordering: hoàn tất cộng, trả hàng trừ) và điểm sao (review).
 */
@ApplicationScoped
public class SalesFeedbackService {

    private static final Logger LOG = Logger.getLogger(SalesFeedbackService.class);

    /** Một dòng đơn: SKU và số lượng. */
    public record Line(String sku, int quantity) {
    }

    @Inject
    ProductRepository products;

    @Inject
    ProcessedEvents processed;

    /**
     * {@code sign} 1 = đơn hoàn tất, -1 = trả hàng. Mongo standalone không có transaction nên đánh dấu event TRƯỚC
     * rồi mới cộng: dừng giữa chừng thì thiếu một lần cộng, không bao giờ cộng hai lần.
     */
    public void recordSales(UUID eventId, List<Line> lines, int sign) {
        if (!processed.markProcessed(eventId)) {
            return;
        }
        lines.forEach(l -> products.addSold(l.sku(), sign * l.quantity()));
    }

    /** Ghi đè điểm sao bằng số tổng mới nhất; bản cũ hơn bị bỏ qua (nhận trùng vô hại, không cần processed_events). */
    public void applyRating(String productId, double average, long count, Instant computedAt) {
        if (!products.updateRating(productId, average, count, computedAt)) {
            LOG.debugf("Bỏ qua điểm sao của %s (không có sản phẩm hoặc bản cũ hơn)", productId);
        }
    }
}
