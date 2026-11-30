package com.pcshop.ai.application.port.out;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.pcshop.ai.domain.KnowledgeRules;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Kho tri thức (vector store): tài liệu, đoạn kèm embedding, truy vấn hybrid. */
public interface KnowledgeStore {

    int STATUS_INDEXED = 3;
    int STATUS_ARCHIVED = 5;

    record NewChunk(int index, String content, String metadataJson, float[] embedding) {
    }

    record ScoredChunk(long chunkId, long documentId, String title, String content,
                       @JsonRawValue @JsonProperty("metadata") String metadataJson,
                       double vectorScore, double textScore) {

        @JsonProperty
        public double score() {
            return KnowledgeRules.hybridScore(vectorScore, textScore);
        }
    }

    record DocumentView(long id, String title, int sourceType, String sourceRef, int status, int chunkCount,
                        String embeddingModel, String errorMessage, Instant indexedAt, UUID createdBy,
                        Instant createdAt, Instant updatedAt) {
    }

    record ChunkView(long id, int chunkIndex, String content, Integer tokenCount,
                     @JsonRawValue @JsonProperty("metadata") String metadataJson) {
    }

    record DocumentPage(List<DocumentView> items, long total) {
    }

    /** Ghi (hoặc ghi đè) một tài liệu cùng toàn bộ đoạn trong MỘT transaction; trả id tài liệu. */
    long saveDocument(String title, int sourceType, String sourceRef, String contentHash, String model,
                      UUID createdBy, List<NewChunk> chunks) throws SQLException;

    /** Dấu vân tay nội dung đang lưu của nguồn; null nếu chưa có. */
    String findContentHash(int sourceType, String sourceRef) throws SQLException;

    /** Hybrid: ứng viên theo vector rồi xếp lại vector + full-text; lọc theo danh mục nếu có. */
    List<ScoredChunk> search(float[] queryEmbedding, String queryText, String category, int k) throws SQLException;

    boolean archive(long documentId) throws SQLException;

    /** Xóa thật đoạn của nguồn (vd sản phẩm bị ẩn); false nếu không có gì để gỡ. */
    boolean archiveBySource(int sourceType, String sourceRef) throws SQLException;

    /** source_ref của các tài liệu còn hiệu lực thuộc một loại nguồn. */
    List<String> activeSourceRefs(int sourceType) throws SQLException;

    DocumentPage listDocuments(Integer sourceType, Integer status, String q, int page, int size) throws SQLException;

    Optional<DocumentView> findDocument(long id) throws SQLException;

    List<ChunkView> listChunks(long documentId) throws SQLException;
}
