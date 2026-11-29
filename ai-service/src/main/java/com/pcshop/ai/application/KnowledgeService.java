package com.pcshop.ai.application;

import com.pcshop.ai.application.port.out.AiPorts.EmbeddingPort;
import com.pcshop.ai.application.port.out.KnowledgeStore;
import com.pcshop.contracts.BusinessException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;

/** Use case kho tri thức cho trang quản trị và cho retriever của trợ lý: tìm kiếm hybrid, xem, gỡ tài liệu. */
@ApplicationScoped
public class KnowledgeService {

    public record DocumentDetail(KnowledgeStore.DocumentView document, List<KnowledgeStore.ChunkView> chunks) {
    }

    @Inject
    EmbeddingPort embeddings;

    @Inject
    KnowledgeStore store;

    /** Embed câu hỏi rồi truy vấn hybrid (vector + full-text), lọc theo danh mục nếu có. */
    public List<KnowledgeStore.ScoredChunk> search(String text, String category, int k) throws Exception {
        return store.search(embeddings.embed(text), text, category, k);
    }

    public KnowledgeStore.DocumentPage documents(Integer sourceType, Integer status, String q, int page, int size)
            throws Exception {
        return store.listDocuments(sourceType, status, q, page, size);
    }

    public DocumentDetail document(long id) throws Exception {
        KnowledgeStore.DocumentView doc = store.findDocument(id)
                .orElseThrow(() -> BusinessException.notFound("tài liệu", id));
        return new DocumentDetail(doc, store.listChunks(id));
    }

    public void archive(long id) throws Exception {
        if (!store.archive(id)) {
            throw BusinessException.notFound("tài liệu đang dùng", id);
        }
    }
}
