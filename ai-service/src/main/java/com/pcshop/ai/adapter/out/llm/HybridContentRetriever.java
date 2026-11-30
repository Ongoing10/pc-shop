package com.pcshop.ai.adapter.out.llm;

import com.pcshop.ai.application.ChatTracker;
import com.pcshop.ai.application.KnowledgeService;
import com.pcshop.ai.application.port.out.KnowledgeStore;
import com.pcshop.ai.domain.KnowledgeRules;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;

/**
 * ContentRetriever của LangChain4j, tự viết thay cho PgVectorEmbeddingStore có sẵn để dùng truy vấn hybrid
 * (vector + full-text + lọc metadata) của {@link KnowledgeService} trên bảng do Flyway quản lý (plan mục 5.2).
 */
@ApplicationScoped
public class HybridContentRetriever implements ContentRetriever {

    private static final Logger LOG = Logger.getLogger(HybridContentRetriever.class);

    @Inject
    KnowledgeService knowledge;

    @Inject
    ChatTracker tracker;

    @Override
    public List<Content> retrieve(Query query) {
        try {
            if (query.metadata() != null) {
                tracker.progress(query.metadata().chatMemoryId(), "Đang tra cứu kho tri thức");
            }
            List<KnowledgeStore.ScoredChunk> hits = knowledge.search(query.text(), null, KnowledgeRules.TOP_K).stream()
                    .filter(c -> c.score() >= KnowledgeRules.MIN_SCORE)
                    .toList();
            if (query.metadata() != null) {
                tracker.chunks(query.metadata().chatMemoryId(),
                        hits.stream().map(KnowledgeStore.ScoredChunk::chunkId).toList());
            }
            return hits.stream()
                    .map(c -> Content.from(TextSegment.from("[" + c.title() + "]\n" + c.content())))
                    .toList();
        } catch (Exception e) {
            // Truy xuất lỗi thì vẫn để LLM trả lời (sẽ nói không đủ thông tin), không làm hỏng cả cuộc chat
            LOG.error("Retrieval failed", e);
            return List.of();
        }
    }
}
