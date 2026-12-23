package com.pcshop.ai.adapter.out.llm;

import com.pcshop.ai.application.port.out.AiPorts.AssistantPort;
import com.pcshop.ai.application.port.out.AiPorts.EmbeddingPort;
import com.pcshop.ai.application.port.out.AiPorts.ModelReadiness;
import com.pcshop.ai.domain.KnowledgeRules;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;

/** Hiện thực port model của ai-service bằng LangChain4j (đổi nhà cung cấp LLM chỉ đụng tới adapter này và cấu hình). */
public final class LangChainAdapters {

    private LangChainAdapters() {
    }

    /** Trợ lý = AI service do Quarkus sinh ({@link ShopAssistant}). */
    @ApplicationScoped
    public static class Assistant implements AssistantPort {

        @Inject
        ShopAssistant assistant;

        @Override
        public String chat(String sessionId, String message) {
            return assistant.chat(sessionId, message);
        }
    }

    @ApplicationScoped
    public static class Embeddings implements EmbeddingPort {

        private static final DocumentSplitter SPLITTER =
                DocumentSplitters.recursive(KnowledgeRules.CHUNK_SIZE, KnowledgeRules.CHUNK_OVERLAP);

        @Inject
        EmbeddingModel model;

        /** Nạp RAG và tìm kiếm báo "đang tải model" thay vì lỗi khó hiểu khi Ollama chưa có model */
        @Inject
        ModelReadiness readiness;

        @ConfigProperty(name = "quarkus.langchain4j.ollama.embedding-model.model-id", defaultValue = "unknown")
        String modelName;

        @Override
        public String modelName() {
            return modelName;
        }

        @Override
        public List<String> split(String content) {
            return SPLITTER.split(Document.from(content)).stream().map(TextSegment::text).toList();
        }

        @Override
        public List<float[]> embedAll(List<String> texts) {
            readiness.requireReady();
            return model.embedAll(texts.stream().map(TextSegment::from).toList()).content().stream()
                    .map(Embedding::vector).toList();
        }

        @Override
        public float[] embed(String text) {
            readiness.requireReady();
            return model.embed(text).content().vector();
        }
    }
}
