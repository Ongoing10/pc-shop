package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.TaxonomyService;
import com.pcshop.catalog.application.view.CatalogViews.CategoryView;
import com.pcshop.contracts.ResponseData;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/** Danh mục (công khai, chỉ bản ghi đang hoạt động). Quản trị: {@link AdminCategoryResource}. */
@Path("/api/v1/categories")
@PermitAll
public class CategoryResource {

    @Inject
    TaxonomyService taxonomy;

    @GET
    public ResponseData<List<CategoryView>> categories() {
        return ResponseData.success(taxonomy.activeCategories());
    }

    @GET
    @Path("/{code}")
    public ResponseData<CategoryView> category(@PathParam("code") String code) {
        return ResponseData.success(taxonomy.activeCategory(code));
    }
}
