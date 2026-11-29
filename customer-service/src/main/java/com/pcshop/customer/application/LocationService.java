package com.pcshop.customer.application;

import com.pcshop.customer.application.port.out.LocationDirectory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;

/** Use case đọc danh mục hành chính cho form địa chỉ. */
@ApplicationScoped
public class LocationService {

    @Inject
    LocationDirectory locations;

    public List<LocationDirectory.ProvinceItem> provinces() {
        return locations.provinces();
    }

    /** Rỗng nếu mã tỉnh/thành không có. */
    public Optional<List<LocationDirectory.Ward>> wards(String provinceCode) {
        return locations.province(provinceCode).map(LocationDirectory.Province::wards);
    }
}
