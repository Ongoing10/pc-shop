package com.pcshop.ordering.application.order;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.ordering.application.port.out.SalesStatsQueries;
import com.pcshop.ordering.application.view.TopProduct;
import com.pcshop.ordering.domain.order.OrderStatus;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thống kê bán hàng cho dashboard admin. Khoảng ngày [from, to] theo ngày tạo đơn; mặc định 30 ngày gần nhất.
 * Doanh thu = đơn COMPLETED; doanh thu gộp = mọi đơn trừ CANCELLED/RETURNED.
 */
@Service
public class SalesStatsService {

    public record Overview(LocalDate from, LocalDate to, long totalOrders, BigDecimal revenue,
                           BigDecimal grossRevenue, Map<Integer, Long> ordersByStatus) {
    }

    private final SalesStatsQueries stats;

    public SalesStatsService(SalesStatsQueries stats) {
        this.stats = stats;
    }

    public Mono<Overview> overview(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        validateRange(start, end);
        return stats.totalsByStatus(start.atStartOfDay(), end.plusDays(1).atStartOfDay()).map(rows -> {
            // đủ 8 trạng thái (0 nếu không có đơn) để biểu đồ không phải tự điền khóa thiếu
            Map<Integer, Long> byStatus = new LinkedHashMap<>();
            for (OrderStatus s : OrderStatus.values()) {
                byStatus.put(s.code(), 0L);
            }
            long total = 0;
            BigDecimal revenue = BigDecimal.ZERO;
            BigDecimal gross = BigDecimal.ZERO;
            for (SalesStatsQueries.StatusTotal r : rows) {
                byStatus.put(r.status(), r.count());
                total += r.count();
                OrderStatus status = OrderStatus.of(r.status());
                if (status == OrderStatus.COMPLETED) {
                    revenue = revenue.add(r.amount());
                }
                if (status != OrderStatus.CANCELLED && status != OrderStatus.RETURNED) {
                    gross = gross.add(r.amount());
                }
            }
            return new Overview(start, end, total, revenue, gross, byStatus);
        });
    }

    /** Sản phẩm bán chạy theo số lượng (không tính đơn CANCELLED/RETURNED). */
    public Mono<List<TopProduct>> topProducts(LocalDate from, LocalDate to, int limit) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        validateRange(start, end);
        return stats.topProducts(start.atStartOfDay(), end.plusDays(1).atStartOfDay(), Math.min(Math.max(limit, 1), 100));
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "from phải trước hoặc bằng to");
        }
        if (from.plusDays(366).isBefore(to)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Khoảng thời gian tối đa 1 năm");
        }
    }
}
