package com.pcshop.inventory.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.PageResponse;
import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.adapter.in.excel.StockExcelService;
import com.pcshop.inventory.application.InventoryAppService;
import com.pcshop.inventory.application.InventoryQueryService;
import com.pcshop.inventory.application.view.InventoryView;
import com.pcshop.inventory.application.view.StockMovementView;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;

import java.time.LocalDate;
import java.util.List;

/**
 * Màn hình quản lý kho của trang admin: xem tồn, nhập kho, lịch sử biến động.
 * Nhập kho từ Excel: {@link AdminStockImportResource}; thống kê sắp hết hàng: {@link AdminInventoryStatsResource}.
 */
@Path("/api/v1/admin/inventory")
public class AdminInventoryResource {

    public record ImportLineRequest(@NotBlank String sku, String productId, @Min(1) int quantity) {
    }

    public record ImportRequest(@NotNull Long warehouseId, String referenceCode, String note,
                                @NotEmpty @Size(max = 200) List<@Valid ImportLineRequest> lines) {
    }

    @Inject
    InventoryQueryService queries;

    @Inject
    InventoryAppService service;

    @Inject
    StockExcelService excel;

    @Inject
    CurrentUser currentUser;

    @GET
    @RolesAllowed({"STAFF", "ADMIN"})
    public ResponseData<PageResponse<InventoryView>> list(@QueryParam("warehouseId") Long warehouseId,
                                                          @QueryParam("lowStock") @DefaultValue("false") boolean lowStock,
                                                          @QueryParam("page") @DefaultValue("0") int page,
                                                          @QueryParam("size") @DefaultValue("20") int size) {
        return ResponseData.success(queries.search(warehouseId, lowStock, page, size));
    }

    /** EXP-3: file Excel tồn kho, cùng bộ lọc với danh sách. */
    @GET
    @Path("/export")
    @RolesAllowed({"STAFF", "ADMIN"})
    @Blocking
    public Response export(@QueryParam("warehouseId") Long warehouseId,
                           @QueryParam("lowStock") @DefaultValue("false") boolean lowStock) {
        return AdminStockImportResource.file(excel.export(warehouseId, lowStock));
    }

    /** Nhập kho nhiều dòng vào một kho (permission inventory:write). */
    @POST
    @Path("/import")
    @Authenticated
    public ResponseData<List<InventoryView>> importStock(@Valid ImportRequest request) {
        AuthUser user = currentUser.requirePermission("inventory:write");
        List<InventoryAppService.StockLine> lines = request.lines().stream()
                .map(l -> new InventoryAppService.StockLine(request.warehouseId(), l.sku(), l.productId(),
                        l.quantity(), request.note()))
                .toList();
        return ResponseData.success(service.importStock(user, request.referenceCode(), lines).inventories());
    }

    @GET
    @Path("/movements")
    @RolesAllowed({"STAFF", "ADMIN"})
    public ResponseData<PageResponse<StockMovementView>> movements(@QueryParam("sku") String sku,
                                                                   @QueryParam("from") LocalDate from,
                                                                   @QueryParam("to") LocalDate to,
                                                                   @QueryParam("page") @DefaultValue("0") int page,
                                                                   @QueryParam("size") @DefaultValue("50") int size) {
        return ResponseData.success(queries.movements(sku, from, to, page, size));
    }
}
