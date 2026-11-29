package com.pcshop.inventory.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.application.InventoryQueryService;
import com.pcshop.inventory.application.WarehouseAppService;
import com.pcshop.inventory.application.view.WarehouseView;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/**
 * Quản lý kho. Xem chi tiết: STAFF/ADMIN; thêm/sửa/bật tắt: ADMIN. Danh sách: {@link WarehouseResource}.
 * Không có DELETE: bảng có is_active nên "xóa" = PATCH .../active.
 */
@Path("/api/v1/admin/warehouses")
public class AdminWarehouseResource {

    public record WarehouseRequest(@NotBlank @Size(max = 20) String code, @NotBlank String name, String address) {
    }

    public record UpdateWarehouseRequest(@NotBlank String name, String address) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record BulkActiveRequest(@NotEmpty List<Long> ids, @NotNull Boolean active) {
    }

    @Inject
    WarehouseAppService service;

    @Inject
    InventoryQueryService queries;

    @GET
    @Path("/{id}")
    @RolesAllowed({"STAFF", "ADMIN"})
    public ResponseData<WarehouseView> detail(@PathParam("id") long id) {
        return ResponseData.success(queries.warehouse(id));
    }

    @POST
    @RolesAllowed("ADMIN")
    public ResponseData<WarehouseView> create(@Valid WarehouseRequest request) {
        return ResponseData.success(service.create(request.code(), request.name(), request.address()));
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public ResponseData<WarehouseView> update(@PathParam("id") long id, @Valid UpdateWarehouseRequest request) {
        return ResponseData.success(service.update(id, request.name(), request.address()));
    }

    @PATCH
    @Path("/{id}/active")
    @RolesAllowed("ADMIN")
    public ResponseData<WarehouseView> setActive(@PathParam("id") long id, @Valid ActiveRequest request) {
        return ResponseData.success(service.setActive(id, request.active()));
    }

    /** Ngừng/mở nhiều kho trong một transaction; id nào không tồn tại thì không đổi gì. */
    @PATCH
    @Path("/bulk/active")
    @RolesAllowed("ADMIN")
    public ResponseData<List<WarehouseView>> setActiveBulk(@Valid BulkActiveRequest request) {
        return ResponseData.success(service.setActiveAll(request.ids(), request.active()));
    }
}
