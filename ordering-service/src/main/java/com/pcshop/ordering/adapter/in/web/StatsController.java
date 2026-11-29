package com.pcshop.ordering.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.ordering.application.order.SalesStatsService;
import com.pcshop.ordering.application.view.TopProduct;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.List;

/** Thống kê bán hàng cho dashboard admin (xem SalesStatsService). */
@RestController
@RequestMapping("/api/v1/admin/stats")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class StatsController {

    private final SalesStatsService stats;

    public StatsController(SalesStatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/overview")
    public Mono<ResponseData<SalesStatsService.Overview>> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return stats.overview(from, to).map(ResponseData::success);
    }

    /** Sản phẩm bán chạy theo số lượng (không tính đơn CANCELLED/RETURNED). */
    @GetMapping("/top-products")
    public Mono<ResponseData<List<TopProduct>>> topProducts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        return stats.topProducts(from, to, limit).map(ResponseData::success);
    }
}
