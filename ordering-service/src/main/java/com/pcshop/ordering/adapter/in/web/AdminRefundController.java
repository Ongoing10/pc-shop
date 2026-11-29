package com.pcshop.ordering.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.ordering.application.payment.RefundAppService;
import com.pcshop.ordering.application.view.RefundSummary;
import com.pcshop.ordering.application.view.RefundView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Yêu cầu hoàn tiền (tạo tự động khi hủy/trả đơn đã thu tiền). Chưa gọi API hoàn tiền của cổng: nhân viên hoàn trên
 * trang quản trị VNPay (hoặc trả tiền mặt với COD) rồi bấm "Đã hoàn". Xem: STAFF/ADMIN; đánh dấu: order:update-status.
 */
@RestController
@RequestMapping("/api/v1/admin/refunds")
public class AdminRefundController {

    public record CompleteRequest(@Size(max = 100) String providerRefundId) {
    }

    private final RefundAppService refunds;

    public AdminRefundController(RefundAppService refunds) {
        this.refunds = refunds;
    }

    /** Danh sách yêu cầu hoàn tiền, mới nhất trước; status 1 = chờ hoàn, 2 = đã hoàn. */
    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public Mono<ResponseData<List<RefundSummary>>> list(@RequestParam(required = false) Integer status) {
        return refunds.list(status).collectList().map(ResponseData::success);
    }

    /** Đánh dấu đã hoàn tiền (xem RefundAppService.complete). */
    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('order:update-status')")
    public Mono<ResponseData<RefundView>> complete(@PathVariable Long id,
                                                   @Valid @RequestBody(required = false) CompleteRequest body) {
        return refunds.complete(id, body == null ? null : body.providerRefundId()).map(ResponseData::success);
    }
}
