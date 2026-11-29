package com.pcshop.media.application;

import com.pcshop.contracts.AuthUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.media.application.port.out.FileStorage;
import com.pcshop.media.application.port.out.MediaFileRepository;
import com.pcshop.media.domain.Actor;
import com.pcshop.media.domain.MediaFile;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

/**
 * Use case file: upload qua service (client → media-service → kho lưu, không dùng presigned URL từ trình duyệt),
 * xem, xóa. Quyền và luật từng bucket nằm ở domain (BucketPolicy, MediaFile).
 */
@ApplicationScoped
public class MediaService {

    private static final Logger log = Logger.getLogger(MediaService.class);

    @Inject
    FileStorage storage;

    @Inject
    MediaFileRepository files;

    @Transactional
    public MediaFileView upload(AuthUser user, String bucket, String fileName, long size, Path content)
            throws Exception {
        MediaFile file = MediaFile.accept(bucket, actor(user), fileName, size, storage.storageType());
        storage.save(bucket, file.objectKey(), content);
        MediaFile saved = files.insert(file);
        saved.publishAt(storage.publicUrl(bucket, saved.objectKey(), saved.id()));
        files.saveUrl(saved);
        return files.view(saved.id()).orElseThrow();
    }

    /** File tồn tại và người gọi được xem; {@code viewer} null = khách vãng lai. */
    public MediaFile readable(long id, AuthUser viewer) {
        MediaFile file = find(id);
        file.requireReadableBy(viewer == null ? null : actor(viewer));
        return file;
    }

    public MediaFileView info(long id, AuthUser viewer) {
        readable(id, viewer);
        return files.view(id).orElseThrow();
    }

    public InputStream open(MediaFile file) throws Exception {
        return storage.open(file.bucket(), file.objectKey());
    }

    /**
     * Xóa thật bản ghi + file (người upload hoặc ADMIN). Xóa bản ghi trước rồi mới xóa file: xóa file lỗi thì
     * exception làm rollback, bản ghi còn nguyên. Service khác đang tham chiếu file (avatar, ảnh sản phẩm) phải tự gỡ.
     */
    @Transactional
    public void delete(AuthUser user, long id) throws Exception {
        MediaFile file = find(id);
        file.requireDeletableBy(actor(user));
        files.delete(file);
        storage.delete(file.bucket(), file.objectKey());
    }

    /**
     * Xóa thật nhiều file, "tất cả hoặc không" với bản ghi: xóa bản ghi trong một transaction, commit xong mới xóa
     * file; file nào xóa lỗi thì chỉ log (bản ghi đã mất, file mồ côi).
     */
    public int deleteAll(AuthUser user, List<Long> ids) {
        Actor actor = actor(user);
        BulkErrors errors = BulkErrors.check(ids);
        List<MediaFile> deleted = QuarkusTransaction.requiringNew().call(() -> {
            List<MediaFile> found = files.findAllById(ids);
            ids.stream().filter(id -> found.stream().noneMatch(f -> f.id().equals(id)))
                    .forEach(id -> errors.add(id, "Không tìm thấy file"));
            found.forEach(f -> errors.tryRun(f.id(), () -> f.requireDeletableBy(actor)));
            errors.throwIfAny();
            found.forEach(files::delete);
            return found;
        });
        for (MediaFile file : deleted) {
            try {
                storage.delete(file.bucket(), file.objectKey());
            } catch (Exception e) {
                log.errorf(e, "Đã xóa bản ghi file %d nhưng không xóa được %s/%s trong storage",
                        file.id(), file.bucket(), file.objectKey());
            }
        }
        return deleted.size();
    }

    private MediaFile find(long id) {
        return files.findById(id).orElseThrow(() -> BusinessException.notFound("file", id));
    }

    private static Actor actor(AuthUser user) {
        return new Actor(user.id(), new HashSet<>(user.roles()), new HashSet<>(user.permissions()));
    }
}
