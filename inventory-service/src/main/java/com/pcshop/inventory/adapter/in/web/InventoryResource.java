package com.pcshop.inventory.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.application.InventoryAppService;
import com.pcshop.inventory.application.InventoryQueryService;
import com.pcshop.inventory.application.view.StockResponse;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;

import java.util.List;

/**
 * Tồn kho (phía khách và API nội bộ). Giữ/nhả/trừ hàng theo đơn: StockSagaService (qua Kafka).
 */
@Path("/api/v1/inventory")
public class InventoryResource {

    public record BatchRequest(@NotEmpty @Size(max = 100) List<String> skus) {
    }

    @Inject
    InventoryQueryService queries;

    @Inject
    InventoryAppService service;

    @Inject
    CurrentUser currentUser;

    /** Công khai: còn hàng không (AI tool checkStock cũng gọi API này). */
    @GET
    @Path("/{sku}")
    @PermitAll
    public ResponseData<StockResponse> stock(@PathParam("sku") String sku) {
        return ResponseData.success(queries.stock(sku));
    }

    /**
     * Tồn kho của nhiều SKU một lần (API nội bộ cho cart/checkout, tránh N+1).
     * SKU chưa có dòng tồn kho nào vẫn trả về với available = 0.
     */
    @POST
    @Path("/batch")
    @PermitAll
    public ResponseData<List<StockResponse>> batch(@Valid BatchRequest request) {
        return ResponseData.success(queries.stocks(request.skus()));
    }

    /** Điều chỉnh tồn kho: cần permission inventory:write; ghi stock_movements loại 4-Điều chỉnh. */
    @PUT
    @Path("/{sku}/adjust")
    @Authenticated
    public ResponseData<StockResponse> adjust(@PathParam("sku") String sku,
                                              @QueryParam("warehouseId") Long warehouseId,
                                              @QueryParam("delta") int delta,
                                              @QueryParam("note") String note) {
        AuthUser user = currentUser.requirePermission("inventory:write");
        service.adjust(user, sku, warehouseId, delta, note);
        return ResponseData.success(queries.stockOrZero(sku));
    }
}
