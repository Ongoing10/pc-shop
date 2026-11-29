package com.pcshop.inventory.adapter.in.web;

import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.application.InventoryQueryService;
import com.pcshop.inventory.application.view.InventoryView;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import java.util.List;

/**
 * Thống kê kho cho dashboard admin. Gateway chỉ chuyển /admin/stats/low-stock sang đây,
 * các /admin/stats/* khác thuộc ordering-service.
 */
@Path("/api/v1/admin/stats")
public class AdminInventoryStatsResource {

    @Inject
    InventoryQueryService queries;

    /** Các dòng tồn kho có số có thể bán không vượt mức tối thiểu. */
    @GET
    @Path("/low-stock")
    @RolesAllowed({"STAFF", "ADMIN"})
    public ResponseData<List<InventoryView>> lowStock() {
        return ResponseData.success(queries.lowStock());
    }
}
