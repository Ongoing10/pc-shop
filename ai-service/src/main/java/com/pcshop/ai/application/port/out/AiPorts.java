package com.pcshop.ai.application.port.out;

import com.pcshop.ai.domain.ProductKnowledge;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Các port còn lại của ai-service: model, catalog, trợ lý, phiên chat, nhật ký yêu cầu. */
public final class AiPorts {

    private AiPorts() {
    }

    /** Model đã sẵn sàng chưa (vd Ollama đang tải model): chưa thì ném BusinessException báo cho người dùng. */
    public interface ModelReadiness {

        void requireReady();
    }

    /** Model embedding và bộ chia đoạn. */
    public interface EmbeddingPort {

        /** Tên model (ghi vào tài liệu, tính vào dấu vân tay nội dung). */
        String modelName();

        /** Chia tài liệu dài theo KnowledgeRules.CHUNK_SIZE / CHUNK_OVERLAP. */
        List<String> split(String content);

        List<float[]> embedAll(List<String> texts);

        float[] embed(String text);
    }

    /** Sản phẩm đang bán trên catalog (API công khai, chỉ ACTIVE). */
    public interface ProductCatalogPort {

        record Page(List<ProductKnowledge> items, int totalPages) {
        }

        Page activePage(int page, int size);

        /** Rỗng nếu sản phẩm không còn đang bán. */
        Optional<ProductKnowledge> active(String sku);
    }

    /** Trợ lý LLM (RAG + tool calling + bộ nhớ theo sessionId). */
    public interface AssistantPort {

        String chat(String sessionId, String message);
    }

    /** Phiên tư vấn của khách (lịch sử để hiện lại, khác bộ nhớ gửi cho model). */
    public interface ChatSessions {

        record Turn(String role, String text, Long requestId, Instant at) {
        }

        record SessionSummary(String sessionId, String title, Instant createdAt, Instant updatedAt) {
        }

        record SessionDetail(String sessionId, String title, Instant createdAt, Instant updatedAt, List<Turn> turns) {
        }

        /** Mở (hoặc tiếp tục) phiên; phiên của người khác thì 403. */
        void open(String sessionId, UUID userId, String firstQuestion);

        void appendTurn(String sessionId, String question, String answer, Long requestId);

        List<SessionSummary> listByUser(UUID userId, int limit);

        SessionDetail detail(String sessionId, UUID userId);

        void delete(String sessionId, UUID userId);
    }

    /** Nhật ký từng câu hỏi (ai_request_logs) và phản hồi của khách. */
    public interface RequestLogs {

        int TYPE_CHAT = 1;
        int STATUS_SUCCESS = 1;
        int STATUS_ERROR = 2;

        record NewLog(String sessionId, UUID userId, int requestType, String model, int latencyMs,
                      List<Long> chunkIds, String toolCallsJson, int status, String errorMessage) {
        }

        long insert(NewLog log) throws SQLException;

        /** false nếu không có câu trả lời này trong phiên. */
        boolean setFeedback(long id, String sessionId, int feedback) throws SQLException;
    }
}
