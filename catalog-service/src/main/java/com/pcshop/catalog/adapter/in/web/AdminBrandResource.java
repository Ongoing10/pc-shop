package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.TaxonomyService;
import com.pcshop.catalog.application.view.CatalogViews.BrandView;
import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.ResponseData;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/**
 * Quản trị thương hiệu (permission product:write). Danh sách công khai: {@link BrandResource}.
 * Không có DELETE: collection dùng is_active, "xóa" = PATCH .../active.
 */
@Path("/api/v1/admin/brands")
@Authenticated
public class AdminBrandResource {

    public record BrandRequest(@NotBlank @Pattern(regexp = "^[A-Z0-9_]+$", message = "Mã chỉ gồm A-Z, 0-9, _")
                               String code,
                               @NotBlank String name, String slug, String logoUrl) {
    }

    public record UpdateBrandRequest(@NotBlank String name, String slug, String logoUrl) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record BulkActiveRequest(@NotEmpty List<String> codes, @NotNull Boolean active) {
    }

    @Inject
    TaxonomyService taxonomy;

    @Inject
    CurrentUser currentUser;

    @GET
    public ResponseData<List<BrandView>> list() {
        requireWrite();
        return ResponseData.success(taxonomy.allBrands());
    }

    @GET
    @Path("/{code}")
    public ResponseData<BrandView> detail(@PathParam("code") String code) {
        requireWrite();
        return ResponseData.success(taxonomy.brand(code));
    }

    @POST
    public ResponseData<BrandView> create(@Valid BrandRequest r) {
        requireWrite();
        return ResponseData.success(taxonomy.createBrand(r.code(), r.name(), r.slug(), r.logoUrl()));
    }

    @PUT
    @Path("/{code}")
    public ResponseData<BrandView> update(@PathParam("code") String code, @Valid UpdateBrandRequest r) {
        requireWrite();
        return ResponseData.success(taxonomy.updateBrand(code, r.name(), r.slug(), r.logoUrl()));
    }

    @PATCH
    @Path("/{code}/active")
    public ResponseData<BrandView> setActive(@PathParam("code") String code, @Valid ActiveRequest request) {
        requireWrite();
        return ResponseData.success(taxonomy.setBrandActive(code, request.active()));
    }

    @PATCH
    @Path("/bulk/active")
    public ResponseData<List<BrandView>> setActiveBulk(@Valid BulkActiveRequest request) {
        requireWrite();
        return ResponseData.success(taxonomy.setBrandsActive(request.codes(), request.active()));
    }

    private void requireWrite() {
        currentUser.requirePermission("product:write");
    }
}
