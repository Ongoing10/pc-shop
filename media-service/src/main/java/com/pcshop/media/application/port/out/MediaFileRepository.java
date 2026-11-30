package com.pcshop.media.application.port.out;

import com.pcshop.media.application.MediaFileView;
import com.pcshop.media.domain.MediaFile;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Lưu / nạp metadata file (bảng media.files). Gọi trong transaction của use case. */
public interface MediaFileRepository {

    Optional<MediaFile> findById(long id);

    List<MediaFile> findAllById(Collection<Long> ids);

    /** Ghi bản ghi mới ngay (cần id để dựng URL); trả bản đã có id. */
    MediaFile insert(MediaFile file);

    /** Cập nhật URL sau khi biết id. */
    void saveUrl(MediaFile file);

    void delete(MediaFile file);

    /** Read model: metadata kèm cột audit. */
    Optional<MediaFileView> view(long id);
}
