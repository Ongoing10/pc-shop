package com.pcshop.media.adapter.out.persistence;

import com.pcshop.media.application.MediaFileView;
import com.pcshop.media.application.port.out.MediaFileRepository;
import com.pcshop.media.domain.MediaFile;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Metadata file trên bảng media.files (Hibernate Panache). */
@ApplicationScoped
public class JpaMediaFileRepository implements MediaFileRepository {

    @ApplicationScoped
    public static class Rows implements PanacheRepository<MediaFileEntity> {
    }

    @Inject
    Rows rows;

    @Override
    public Optional<MediaFile> findById(long id) {
        return rows.findByIdOptional(id).map(JpaMediaFileRepository::toDomain);
    }

    @Override
    public List<MediaFile> findAllById(Collection<Long> ids) {
        return rows.list("id in ?1", ids).stream().map(JpaMediaFileRepository::toDomain).toList();
    }

    @Override
    public MediaFile insert(MediaFile f) {
        MediaFileEntity e = new MediaFileEntity();
        e.fileName = f.fileName();
        e.storageType = f.storageType();
        e.objectKey = f.objectKey();
        e.bucket = f.bucket();
        e.url = f.url();
        e.mimeType = f.mimeType();
        e.fileSize = f.fileSize();
        e.checksum = f.checksum();
        rows.persist(e);
        rows.flush();
        return toDomain(e);
    }

    @Override
    public void saveUrl(MediaFile f) {
        rows.findById(f.id()).url = f.url();
        rows.flush();
    }

    @Override
    public void delete(MediaFile f) {
        rows.deleteById(f.id());
        rows.flush();
    }

    @Override
    public Optional<MediaFileView> view(long id) {
        return rows.findByIdOptional(id).map(e -> new MediaFileView(e.createdBy, e.createdAt, e.updatedBy,
                e.updatedAt, e.id, e.fileName, e.storageType, e.objectKey, e.bucket, e.url, e.mimeType, e.fileSize,
                e.checksum));
    }

    static MediaFile toDomain(MediaFileEntity e) {
        return MediaFile.restore(e.id, e.fileName, e.storageType, e.objectKey, e.bucket, e.url, e.mimeType,
                e.fileSize, e.checksum, e.createdBy);
    }
}
