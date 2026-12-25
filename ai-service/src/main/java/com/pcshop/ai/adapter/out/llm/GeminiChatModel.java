package com.pcshop.ai.adapter.out.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Model chat gọi thẳng Gemini API (generateContent), thay cho quarkus-langchain4j-ai-gemini 1.0.2. Extension đó gom lời gọi
 * tool và kết quả vào HashMap theo TÊN tool rồi dồn xuống cuối hội thoại: hai lần gọi getPrice ghi đè nhau, model không
 * thấy kết quả nên gọi lại mãi ("exceeded 10 sequential tool executions"); nó cũng không gửi thoughtSignature mà mọi model
 * Gemini hiện hành bắt buộc cho lời gọi tool. Ở đây giữ nguyên thứ tự, gộp các kết quả của một lượt gọi song song vào cùng
 * một content, và gắn chữ ký giả Google cho phép dùng với lời gọi tool do client dựng lại.
 * Cấu hình: pcshop.ai.gemini.* (application.properties). ShopAssistant lấy model qua {@link Supplier}.
 */
public class GeminiChatModel implements ChatModel {

    static final String DUMMY_SIGNATURE = "skip_thought_signature_validator";
    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String apiKey;
    private final String modelId;
    private final double temperature;
    private final int maxOutputTokens;
    private final Optional<Integer> thinkingBudget;
    private final Duration timeout;
    private final HttpClient http;

    GeminiChatModel(Config config) {
        this.apiKey = config.getOptionalValue("pcshop.ai.gemini.api-key", String.class).orElse("");
        this.modelId = config.getValue("pcshop.ai.gemini.model-id", String.class);
        this.temperature = config.getOptionalValue("pcshop.ai.gemini.temperature", Double.class).orElse(0.2);
        this.maxOutputTokens = config.getOptionalValue("pcshop.ai.gemini.max-output-tokens", Integer.class).orElse(2048);
        this.thinkingBudget = config.getOptionalValue("pcshop.ai.gemini.thinking-budget", Integer.class);
        this.timeout = config.getOptionalValue("pcshop.ai.gemini.timeout", Duration.class).orElse(Duration.ofSeconds(60));
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /** Dùng trong @RegisterAiService(chatLanguageModelSupplier = ...): một model cho cả ứng dụng. */
    public static class Supplier implements java.util.function.Supplier<ChatModel> {

        private static volatile GeminiChatModel instance;

        @Override
        public ChatModel get() {
            if (instance == null) {
                synchronized (Supplier.class) {
                    if (instance == null) {
                        instance = new GeminiChatModel(ConfigProvider.getConfig());
                    }
                }
            }
            return instance;
        }
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình GEMINI_API_KEY cho ai-service");
        }
        String body;
        try {
            body = JSON.writeValueAsString(toRequest(request.messages(), request.toolSpecifications()));
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được request Gemini", e);
        }
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(BASE_URL + modelId + ":generateContent"))
                // key ở header, không để trong URL (URL hay bị ghi ra log)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Gọi Gemini lỗi: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Gọi Gemini bị ngắt", e);
        }
        try {
            JsonNode json = JSON.readTree(response.body());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Gemini trả HTTP " + response.statusCode() + ": "
                        + json.path("error").path("message").asText(response.body()));
            }
            return toResponse(json);
        } catch (IOException e) {
            throw new IllegalStateException("Không đọc được phản hồi Gemini (HTTP " + response.statusCode() + ")", e);
        }
    }

    ObjectNode toRequest(List<ChatMessage> messages, List<ToolSpecification> tools) {
        ObjectNode root = JSON.createObjectNode();
        ArrayNode contents = root.putArray("contents");
        StringBuilder system = new StringBuilder();
        for (ChatMessage message : messages) {
            if (message instanceof SystemMessage s) {
                system.append(system.isEmpty() ? "" : "\n\n").append(s.text());
            } else if (message instanceof UserMessage u) {
                addContent(contents, "user").add(textPart(userText(u)));
            } else if (message instanceof AiMessage ai) {
                ArrayNode parts = addContent(contents, "model");
                if (ai.text() != null && !ai.text().isBlank()) {
                    parts.add(textPart(ai.text()));
                }
                if (ai.hasToolExecutionRequests()) {
                    for (ToolExecutionRequest call : ai.toolExecutionRequests()) {
                        ObjectNode part = parts.addObject();
                        ObjectNode functionCall = part.putObject("functionCall");
                        functionCall.put("name", call.name());
                        functionCall.set("args", parseArguments(call.arguments()));
                        part.put("thoughtSignature", DUMMY_SIGNATURE);
                    }
                }
            } else if (message instanceof ToolExecutionResultMessage result) {
                // Kết quả của các lời gọi song song phải nằm chung một content, theo đúng thứ tự lời gọi
                ArrayNode parts = lastFunctionResponses(contents);
                if (parts == null) {
                    parts = addContent(contents, "user");
                }
                ObjectNode functionResponse = parts.addObject().putObject("functionResponse");
                functionResponse.put("name", result.toolName());
                functionResponse.putObject("response").put("content", result.text());
            }
        }
        if (!system.isEmpty()) {
            root.putObject("systemInstruction").putArray("parts").add(textPart(system.toString()));
        }
        if (tools != null && !tools.isEmpty()) {
            ArrayNode declarations = root.putArray("tools").addObject().putArray("functionDeclarations");
            for (ToolSpecification tool : tools) {
                ObjectNode declaration = declarations.addObject();
                declaration.put("name", tool.name());
                if (tool.description() != null) {
                    declaration.put("description", tool.description());
                }
                if (tool.parameters() != null && !tool.parameters().properties().isEmpty()) {
                    declaration.set("parameters", schema(tool.parameters()));
                }
            }
        }
        ObjectNode generation = root.putObject("generationConfig");
        generation.put("temperature", temperature);
        generation.put("maxOutputTokens", maxOutputTokens);
        thinkingBudget.ifPresent(b -> generation.putObject("thinkingConfig").put("thinkingBudget", b));
        return root;
    }

    ChatResponse toResponse(JsonNode json) {
        JsonNode candidate = json.path("candidates").path(0);
        StringBuilder text = new StringBuilder();
        List<ToolExecutionRequest> calls = new ArrayList<>();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.has("functionCall")) {
                JsonNode call = part.get("functionCall");
                calls.add(ToolExecutionRequest.builder()
                        .id(call.path("id").asText("call_" + calls.size()))
                        .name(call.path("name").asText())
                        .arguments(call.path("args").isMissingNode() ? "{}" : call.get("args").toString())
                        .build());
            } else if (part.has("text") && !part.path("thought").asBoolean(false)) {
                text.append(part.get("text").asText());
            }
        }
        AiMessage aiMessage;
        if (!calls.isEmpty()) {
            aiMessage = text.isEmpty() ? AiMessage.from(calls) : AiMessage.from(text.toString(), calls);
        } else if (!text.isEmpty()) {
            aiMessage = AiMessage.from(text.toString());
        } else {
            String reason = candidate.path("finishReason").asText(json.path("promptFeedback").path("blockReason").asText("không rõ"));
            throw new IllegalStateException("Gemini không trả nội dung (lý do: " + reason + ")");
        }
        JsonNode usage = json.path("usageMetadata");
        return ChatResponse.builder()
                .aiMessage(aiMessage)
                .modelName(modelId)
                .tokenUsage(new TokenUsage(usage.path("promptTokenCount").asInt(0), usage.path("candidatesTokenCount").asInt(0)))
                .finishReason(calls.isEmpty() ? finishReason(candidate.path("finishReason").asText()) : FinishReason.TOOL_EXECUTION)
                .build();
    }

    private static FinishReason finishReason(String reason) {
        return switch (reason) {
            case "STOP" -> FinishReason.STOP;
            case "MAX_TOKENS" -> FinishReason.LENGTH;
            case "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT" -> FinishReason.CONTENT_FILTER;
            default -> FinishReason.OTHER;
        };
    }

    /** JSON schema của langchain4j -> Schema (OpenAPI rút gọn) của Gemini */
    static ObjectNode schema(JsonSchemaElement element) {
        ObjectNode node = JSON.createObjectNode();
        String description = null;
        if (element instanceof JsonObjectSchema o) {
            node.put("type", "OBJECT");
            ObjectNode properties = node.putObject("properties");
            for (Map.Entry<String, JsonSchemaElement> p : o.properties().entrySet()) {
                properties.set(p.getKey(), schema(p.getValue()));
            }
            if (o.required() != null && !o.required().isEmpty()) {
                ArrayNode required = node.putArray("required");
                o.required().forEach(required::add);
            }
            description = o.description();
        } else if (element instanceof JsonArraySchema a) {
            node.put("type", "ARRAY");
            node.set("items", a.items() == null ? JSON.createObjectNode().put("type", "STRING") : schema(a.items()));
            description = a.description();
        } else if (element instanceof JsonEnumSchema e) {
            node.put("type", "STRING");
            ArrayNode values = node.putArray("enum");
            e.enumValues().forEach(values::add);
            description = e.description();
        } else if (element instanceof JsonIntegerSchema i) {
            node.put("type", "INTEGER");
            description = i.description();
        } else if (element instanceof JsonNumberSchema n) {
            node.put("type", "NUMBER");
            description = n.description();
        } else if (element instanceof JsonBooleanSchema b) {
            node.put("type", "BOOLEAN");
            description = b.description();
        } else {
            node.put("type", "STRING");
            if (element instanceof JsonStringSchema s) {
                description = s.description();
            }
        }
        if (description != null) {
            node.put("description", description);
        }
        return node;
    }

    private static ArrayNode addContent(ArrayNode contents, String role) {
        ObjectNode content = contents.addObject();
        content.put("role", role);
        return content.putArray("parts");
    }

    /** parts của content cuối nếu nó chỉ gồm functionResponse (đang gom kết quả của cùng một lượt gọi tool) */
    private static ArrayNode lastFunctionResponses(ArrayNode contents) {
        if (contents.isEmpty()) {
            return null;
        }
        JsonNode parts = contents.get(contents.size() - 1).path("parts");
        if (parts.isEmpty() || !parts.get(0).has("functionResponse")) {
            return null;
        }
        return (ArrayNode) parts;
    }

    private static ObjectNode textPart(String text) {
        return JSON.createObjectNode().put("text", text);
    }

    private static String userText(UserMessage message) {
        if (message.hasSingleText()) {
            return message.singleText();
        }
        StringBuilder text = new StringBuilder();
        for (Content content : message.contents()) {
            if (content instanceof TextContent t) {
                text.append(text.isEmpty() ? "" : "\n").append(t.text());
            }
        }
        return text.toString();
    }

    private static JsonNode parseArguments(String arguments) {
        try {
            return arguments == null || arguments.isBlank() ? JSON.createObjectNode() : JSON.readTree(arguments);
        } catch (IOException e) {
            return JSON.createObjectNode();
        }
    }
}
