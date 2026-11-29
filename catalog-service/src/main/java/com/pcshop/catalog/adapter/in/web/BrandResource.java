package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.TaxonomyService;
import com.pcshop.catalog.application.view.CatalogViews.BrandView;
import com.pcshop.contracts.ResponseData;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/** Thương hiệu (công khai, chỉ bản ghi đang hoạt động). Quản trị: {@link AdminBrandResource}. */
@Path("/api/v1/brands")
@PermitAll
public class BrandResource {

    @Inject
    TaxonomyService taxonomy;

    @GET
    public ResponseData<List<BrandView>> brands() {
        return ResponseData.success(taxonomy.activeBrands());
    }

    @GET
    @Path("/{code}")
    public ResponseData<BrandView> brand(@PathParam("code") String code) {
        return ResponseData.success(taxonomy.activeBrand(code));
    }
}
