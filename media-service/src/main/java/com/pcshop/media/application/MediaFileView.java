package com.pcshop.media.application;

import java.time.LocalDateTime;
import java.util.UUID;

/** Metadata file trả cho client (JSON giữ đúng tên và thứ tự trường như trước khi chuyển DDD). */
public record MediaFileView(UUID createdBy, LocalDateTime createdAt, UUID updatedBy, LocalDateTime updatedAt, Long id,
                            String fileName, int storageType, String objectKey, String bucket, String url,
                            String mimeType, long fileSize, String checksum) {
}
