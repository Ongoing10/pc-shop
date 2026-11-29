package com.pcshop.media.domain;

import com.pcshop.kernel.DomainException;

import java.util.UUID;

/**
 * Aggregate metadata một file đã upload. Nội dung file nằm ở kho lưu (FileStorage), không lưu trong DB.
 * Xóa thật (người upload hoặc ADMIN). {@code id} null khi chưa lưu.
 */
public final class MediaFile {

    private final Long id;
    private final String fileName;
    /** 1-SUPABASE, 2-LOCAL_DISK */
    private final int storageType;
    private final String objectKey;
    private final String bucket;
    private String url;
    private final String mimeType;
    private final long fileSize;
    private final String checksum;
    private final UUID uploadedBy;

    private MediaFile(Long id, String fileName, int storageType, String objectKey, String bucket, String url,
                      String mimeType, long fileSize, String checksum, UUID uploadedBy) {
        this.id = id;
        this.fileName = fileName;
        this.storageType = storageType;
        this.objectKey = objectKey;
        this.bucket = bucket;
        this.url = url;
        this.mimeType = mimeType;
        this.fileSize = fileSize;
        this.checksum = checksum;
        this.uploadedBy = uploadedBy;
    }

    /**
     * Nhận một file upload theo luật của bucket: quyền upload, đuôi file, dung lượng.
     * Object key = UUID ngẫu nhiên + đuôi (không dùng tên người dùng đặt).
     */
    public static MediaFile accept(String bucket, Actor actor, String fileName, long size, int storageType) {
        BucketPolicy policy = bucket == null ? null : BucketPolicy.ALL.get(bucket);
        if (policy == null) {
            throw DomainException.rule("Thiếu file hoặc bucket không hợp lệ " + BucketPolicy.ALL.keySet());
        }
        if (!policy.canUpload().test(actor)) {
            throw DomainException.forbidden("Bạn không được upload vào bucket " + bucket);
        }
        String extension = BucketPolicy.extension(fileName);
        String mimeType = policy.mimeOf(extension).orElseThrow(() -> DomainException.rule(
                "Bucket " + bucket + " chỉ nhận file " + policy.mimeByExtension().keySet()));
        if (size > policy.maxBytes()) {
            throw DomainException.rule("File vượt quá " + policy.maxBytes() / (1024 * 1024) + " MB");
        }
        return new MediaFile(null, fileName, storageType, UUID.randomUUID() + extension, bucket, null, mimeType, size,
                null, actor.id());
    }

    public static MediaFile restore(Long id, String fileName, int storageType, String objectKey, String bucket,
                                    String url, String mimeType, long fileSize, String checksum, UUID uploadedBy) {
        return new MediaFile(id, fileName, storageType, objectKey, bucket, url, mimeType, fileSize, checksum,
                uploadedBy);
    }

    /** URL để client tải / hiển thị, có sau khi lưu (cần id). */
    public void publishAt(String url) {
        this.url = url;
    }

    /** Bucket nội bộ: chỉ ADMIN hoặc knowledge:write. {@code viewer} null = khách vãng lai. */
    public void requireReadableBy(Actor viewer) {
        BucketPolicy policy = policy();
        if ((policy == null || policy.internal()) && (viewer == null || !BucketPolicy.canManageKnowledge(viewer))) {
            throw DomainException.forbidden("File nội bộ");
        }
    }

    public void requireDeletableBy(Actor actor) {
        if (!actor.id().equals(uploadedBy) && !actor.hasRole("ADMIN")) {
            throw DomainException.forbidden("Chỉ người upload hoặc ADMIN được xóa file này");
        }
    }

    /**
     * MIME khi trả nội dung, tính lại theo đuôi của object key (file cũ upload trước khi có BucketPolicy có thể mang
     * Content-Type tùy ý); null = đuôi không được phép, trả dạng tải về.
     */
    public String servedMimeType() {
        BucketPolicy policy = policy();
        return policy == null ? null : policy.mimeOf(BucketPolicy.extension(objectKey)).orElse(null);
    }

    public boolean isInternal() {
        BucketPolicy policy = policy();
        return policy == null || policy.internal();
    }

    private BucketPolicy policy() {
        return BucketPolicy.ALL.get(bucket);
    }

    public Long id() { return id; }
    public String fileName() { return fileName; }
    public int storageType() { return storageType; }
    public String objectKey() { return objectKey; }
    public String bucket() { return bucket; }
    public String url() { return url; }
    public String mimeType() { return mimeType; }
    public long fileSize() { return fileSize; }
    public String checksum() { return checksum; }
    public UUID uploadedBy() { return uploadedBy; }
}
