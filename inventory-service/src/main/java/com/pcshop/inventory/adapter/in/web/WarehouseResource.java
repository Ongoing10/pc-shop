package com.pcshop.inventory.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.application.InventoryQueryService;
import com.pcshop.inventory.application.view.WarehouseView;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import java.util.List;

/**
 * Danh sách kho cho STAFF/ADMIN (cần để lọc tồn kho). Quản trị kho: {@link AdminWarehouseResource}.
 * Mỗi resource một @Path gốc riêng: Quarkus chọn lớp theo @Path khớp dài nhất rồi mới tìm method trong lớp đó.
 */
@Path("/api/v1/warehouses")
public class WarehouseResource {

    @Inject
    InventoryQueryService queries;

    @GET
    @RolesAllowed({"STAFF", "ADMIN"})
    public ResponseData<List<WarehouseView>> list() {
        return ResponseData.success(queries.warehouses());
    }
}
