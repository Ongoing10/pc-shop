package com.pcshop.ai.domain;

import com.pcshop.kernel.DomainException;

import java.util.UUID;
import java.util.regex.Pattern;

/** Quy tắc của phiên tư vấn (domain service, thuần). */
public final class ChatRules {

    private static final Pattern SESSION_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private ChatRules() {
    }

    /** Phiên mới khi client không gửi; gửi thì phải đúng định dạng. */
    public static String sessionIdOrNew(String requested) {
        if (requested == null || requested.isBlank()) {
            return UUID.randomUUID().toString();
        }
        if (!SESSION_ID.matcher(requested).matches()) {
            throw DomainException.rule("sessionId không hợp lệ");
        }
        return requested;
    }

    /** Phản hồi về câu trả lời: 1 (hữu ích) hoặc -1 (không hữu ích). */
    public static void checkFeedback(int value) {
        if (value != 1 && value != -1) {
            throw DomainException.rule("Phản hồi chỉ nhận 1 (hữu ích) hoặc -1 (không hữu ích)");
        }
    }
}
