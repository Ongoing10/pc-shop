package com.pcshop.customer.adapter.in.web;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ResponseData;
import com.pcshop.customer.application.LocationService;
import com.pcshop.customer.application.port.out.LocationDirectory;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/** Danh mục hành chính 2 cấp cho form địa chỉ (công khai). */
@Path("/api/v1/locations")
@PermitAll
public class LocationResource {

    @Inject
    LocationService locations;

    @GET
    @Path("/provinces")
    public ResponseData<List<LocationDirectory.ProvinceItem>> provinces() {
        return ResponseData.success(locations.provinces());
    }

    @GET
    @Path("/provinces/{code}/wards")
    public ResponseData<List<LocationDirectory.Ward>> wards(@PathParam("code") String code) {
        return ResponseData.success(locations.wards(code)
                .orElseThrow(() -> BusinessException.notFound("tỉnh/thành", code)));
    }
}
