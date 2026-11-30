package com.pcshop.customer.adapter.out.location;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.customer.application.port.out.LocationDirectory;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Danh mục hành chính 2 cấp (tỉnh/thành → phường/xã), dữ liệu tĩnh đọc một lần từ
 * resources/locations/vn-locations.json lúc khởi động. Dữ liệu hiện là bản TẠM (xem "_note" trong file).
 */
@Startup
@ApplicationScoped
public class JsonLocationCatalog implements LocationDirectory {

    record LocationFile(List<Province> provinces) {
    }

    private Map<String, Province> provinces = Map.of();

    @PostConstruct
    void load() {
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("locations/vn-locations.json")) {
            if (in == null) {
                throw new IllegalStateException("Thiếu file locations/vn-locations.json");
            }
            Map<String, Province> byCode = new LinkedHashMap<>();
            for (Province p : mapper.readValue(in, LocationFile.class).provinces()) {
                byCode.put(p.code(), p);
            }
            provinces = byCode;
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được danh mục hành chính", e);
        }
    }

    @Override
    public List<ProvinceItem> provinces() {
        return provinces.values().stream().map(p -> new ProvinceItem(p.code(), p.name())).toList();
    }

    @Override
    public Optional<Province> province(String code) {
        return Optional.ofNullable(provinces.get(code));
    }

    @Override
    public Optional<Ward> ward(String provinceCode, String wardCode) {
        return province(provinceCode).flatMap(p -> p.wards().stream()
                .filter(w -> w.code().equals(wardCode)).findFirst());
    }
}
