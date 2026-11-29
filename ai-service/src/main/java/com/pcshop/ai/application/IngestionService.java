package com.pcshop.ai.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pcshop.ai.application.port.out.AiPorts.EmbeddingPort;
import com.pcshop.ai.application.port.out.KnowledgeStore;
import com.pcshop.ai.domain.KnowledgeRules;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pipeline ingest (plan mục 5.1): chia đoạn → embedding → lưu vector store kèm metadata.
 * Embedding được tính TRƯỚC khi mở transaction (gọi model chậm, không giữ kết nối DB trong lúc chờ).
 */
@ApplicationScoped
public class IngestionService {

    @Inject
    EmbeddingPort embeddings;

    @Inject
    KnowledgeStore store;

    @Inject
    ObjectMapper json;

    public record IngestResult(long documentId, int chunkCount, boolean skipped) {
    }

    /**
     * @param splitIntoChunks false với sản phẩm (mỗi sản phẩm là một đoạn), true với tài liệu dài
     */
    public IngestResult ingest(String title, int sourceType, String sourceRef, String content,
                               Map<String, Object> metadata, boolean splitIntoChunks, UUID createdBy) throws Exception {
        String hash = KnowledgeRules.fingerprint(embeddings.modelName(), title, content, metadata);
        if (sourceRef != null && hash.equals(store.findContentHash(sourceType, sourceRef))) {
            return new IngestResult(-1, 0, true);                // nội dung không đổi, khỏi embed lại
        }

        List<String> segments = splitIntoChunks ? embeddings.split(content) : List.of(content);
        List<float[]> vectors = embeddings.embedAll(segments);

        String metadataJson = json.writeValueAsString(metadata == null ? Map.of() : metadata);
        List<KnowledgeStore.NewChunk> newChunks = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            newChunks.add(new KnowledgeStore.NewChunk(i, segments.get(i), metadataJson, vectors.get(i)));
        }
        long id = store.saveDocument(title, sourceType, sourceRef, hash, embeddings.modelName(), createdBy, newChunks);
        return new IngestResult(id, newChunks.size(), false);
    }
}
