package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.PcBuildService;
import com.pcshop.catalog.application.view.CatalogViews.PcBuildView;
import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.ResponseData;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Cấu hình PC (PC Builder). Xem: chủ cấu hình, STAFF/ADMIN, hoặc ai cũng xem được nếu công khai.
 * Sửa/xóa: chỉ chủ cấu hình (quy tắc trong aggregate PcBuild).
 */
@Path("/api/v1/pc-builds")
public class PcBuildResource {

    public record ItemRequest(@NotBlank String sku, @Min(1) @Max(8) int quantity) {
    }

    public record BuildRequest(@Size(max = 255) String name, String purpose, @PositiveOrZero BigDecimal budget,
                               @NotEmpty @Size(max = 20) List<@Valid ItemRequest> items, Boolean isPublic) {

        PcBuildService.BuildInput input() {
            return new PcBuildService.BuildInput(name, purpose, budget,
                    items.stream().map(i -> new PcBuildService.Line(i.sku(), i.quantity())).toList(), isPublic);
        }
    }

    public record BulkDeleteRequest(@NotEmpty @Size(max = 100) List<String> codes) {
    }

    @Inject
    PcBuildService builds;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/my")
    @Authenticated
    public ResponseData<List<PcBuildView>> mine() {
        return ResponseData.success(builds.mine(currentUser.require()));
    }

    @GET
    @Path("/{code}")
    @PermitAll
    public ResponseData<PcBuildView> byCode(@PathParam("code") String code) {
        return ResponseData.success(builds.view(code, currentUser.get().orElse(null)));
    }

    @POST
    @Authenticated
    public ResponseData<PcBuildView> create(@Valid BuildRequest request) {
        return ResponseData.success(builds.create(currentUser.require(), request.input()));
    }

    @PUT
    @Path("/{code}")
    @Authenticated
    public ResponseData<PcBuildView> update(@PathParam("code") String code, @Valid BuildRequest request) {
        return ResponseData.success(builds.update(currentUser.require(), code, request.input()));
    }

    /** Xóa thật (đơn hàng đặt từ cấu hình đã có snapshot linh kiện). */
    @DELETE
    @Path("/{code}")
    @Authenticated
    public ResponseData<Void> delete(@PathParam("code") String code) {
        builds.delete(currentUser.require(), code);
        return ResponseData.success(null);
    }

    /** Xóa thật nhiều cấu hình của chính mình; một mã không tồn tại hoặc của người khác thì không xóa gì. */
    @POST
    @Path("/bulk-delete")
    @Authenticated
    public ResponseData<Map<String, Long>> deleteAll(@Valid BulkDeleteRequest request) {
        return ResponseData.success(Map.of("deleted", builds.deleteAll(currentUser.require(), request.codes())));
    }
}
