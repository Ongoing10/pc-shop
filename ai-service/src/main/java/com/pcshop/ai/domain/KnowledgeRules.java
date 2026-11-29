package com.pcshop.ai.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

/**
 * Quy tắc của kho tri thức (domain service, thuần):
 * <ul>
 *   <li>tài liệu dài chia đoạn ~2000 ký tự, chồng nhau 200 (khoảng 500 / 50 token); sản phẩm là một đoạn</li>
 *   <li>dấu vân tay nội dung: không đổi thì không embed lại (tiết kiệm lời gọi model)</li>
 *   <li>truy xuất: tối đa 4 đoạn, điểm tối thiểu 0.35; điểm = 0.7 vector + 0.3 full-text</li>
 * </ul>
 */
public final class KnowledgeRules {

    public static final int CHUNK_SIZE = 2000;
    public static final int CHUNK_OVERLAP = 200;
    /** 4 đoạn × tối đa ~2000 ký tự: vừa ngữ cảnh của model cùng system prompt và bộ nhớ hội thoại. */
    public static final int TOP_K = 4;
    public static final double MIN_SCORE = 0.35;
    public static final double VECTOR_WEIGHT = 0.7;
    public static final double TEXT_WEIGHT = 0.3;

    private KnowledgeRules() {
    }

    /**
     * SHA-256 của model embedding + nội dung + metadata. Có tên model: đổi model embedding (vd bge-m3 → Gemini)
     * thì lần nạp sau tự embed lại, không giữ vector cũ.
     */
    public static String fingerprint(String embeddingModel, String title, String content, Map<String, Object> metadata) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    (embeddingModel + "\n" + title + "\n" + content + "\n" + metadata).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Điểm xếp hạng lại của truy vấn hybrid. */
    public static double hybridScore(double vectorScore, double textScore) {
        return VECTOR_WEIGHT * vectorScore + TEXT_WEIGHT * textScore;
    }
}
