package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.build.PcBuild;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp aggregate PcBuild. */
public interface PcBuildRepository {

    Optional<PcBuild> findByCode(String code);

    List<PcBuild> findByCodes(Collection<String> codes);

    /** Mới nhất trước. */
    List<PcBuild> listByUser(String userId);

    PcBuild insert(PcBuild build);

    void update(PcBuild build);

    void delete(PcBuild build);

    /** Xóa các cấu hình có mã trong {@code codes} của {@code userId}; trả số đã xóa. */
    long deleteOwned(Collection<String> codes, String userId);
}
