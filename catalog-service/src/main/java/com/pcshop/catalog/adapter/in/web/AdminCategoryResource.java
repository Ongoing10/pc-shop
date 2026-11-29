package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.TaxonomyService;
import com.pcshop.catalog.application.view.CatalogViews.CategoryView;
import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.AuthUser;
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
 * Quản trị danh mục (permission product:write). Danh sách công khai: {@link CategoryResource}.
 * Không có DELETE: collection dùng is_active, "xóa" = PATCH .../active.
 */
@Path("/api/v1/admin/categories")
@Authenticated
public class AdminCategoryResource {

    public record CategoryRequest(@NotBlank @Pattern(regexp = "^[A-Z0-9_]+$", message = "Mã chỉ gồm A-Z, 0-9, _")
                                  String code,
                                  @NotBlank String name, String slug, String pcSlot, Integer sortOrder) {
    }

    public record UpdateCategoryRequest(@NotBlank String name, String slug, String pcSlot, Integer sortOrder) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record BulkActiveRequest(@NotEmpty List<String> codes, @NotNull Boolean active) {
    }

    @Inject
    TaxonomyService taxonomy;

    @Inject
    CurrentUser currentUser;

    /** Cả danh mục đang ẩn (để bật lại). */
    @GET
    public ResponseData<List<CategoryView>> list() {
        requireWrite();
        return ResponseData.success(taxonomy.allCategories());
    }

    @GET
    @Path("/{code}")
    public ResponseData<CategoryView> detail(@PathParam("code") String code) {
        requireWrite();
        return ResponseData.success(taxonomy.category(code));
    }

    @POST
    public ResponseData<CategoryView> create(@Valid CategoryRequest r) {
        return ResponseData.success(taxonomy.createCategory(requireWrite(), r.code(), r.name(), r.slug(), r.pcSlot(),
                r.sortOrder()));
    }

    @PUT
    @Path("/{code}")
    public ResponseData<CategoryView> update(@PathParam("code") String code, @Valid UpdateCategoryRequest r) {
        return ResponseData.success(taxonomy.updateCategory(requireWrite(), code, r.name(), r.slug(), r.pcSlot(),
                r.sortOrder()));
    }

    @PATCH
    @Path("/{code}/active")
    public ResponseData<CategoryView> setActive(@PathParam("code") String code, @Valid ActiveRequest request) {
        return ResponseData.success(taxonomy.setCategoryActive(requireWrite(), code, request.active()));
    }

    /** Ẩn/hiện nhiều danh mục; mã nào không tồn tại thì không đổi gì. */
    @PATCH
    @Path("/bulk/active")
    public ResponseData<List<CategoryView>> setActiveBulk(@Valid BulkActiveRequest request) {
        return ResponseData.success(taxonomy.setCategoriesActive(requireWrite(), request.codes(), request.active()));
    }

    private AuthUser requireWrite() {
        return currentUser.requirePermission("product:write");
    }
}
