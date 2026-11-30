package com.pcshop.customer.application.port.out;

import java.util.List;
import java.util.Optional;

/** Danh mục hành chính 2 cấp (tỉnh/thành → phường/xã): dữ liệu tham chiếu tĩnh. */
public interface LocationDirectory {

    record Ward(String code, String name) {
    }

    record Province(String code, String name, List<Ward> wards) {
    }

    /** Tỉnh/thành không kèm danh sách phường/xã (cho API danh sách). */
    record ProvinceItem(String code, String name) {
    }

    List<ProvinceItem> provinces();

    Optional<Province> province(String code);

    Optional<Ward> ward(String provinceCode, String wardCode);
}
