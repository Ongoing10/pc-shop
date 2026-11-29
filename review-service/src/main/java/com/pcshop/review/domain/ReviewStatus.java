package com.pcshop.review.domain;

import java.util.EnumSet;
import java.util.Set;

/** Trạng thái kiểm duyệt; {@link #code} lưu trường reviews.status và trả cho client. */
public enum ReviewStatus {
    PENDING(1),
    APPROVED(2),
    REJECTED(3),
    DELETED_BY_USER(4);

    /** Duyệt: từ chờ duyệt, hoặc duyệt lại review đã từ chối. */
    static final Set<ReviewStatus> APPROVE_FROM = EnumSet.of(PENDING, REJECTED);
    /** Từ chối: từ chờ duyệt, hoặc gỡ review đã duyệt (vi phạm phát hiện sau). */
    static final Set<ReviewStatus> REJECT_FROM = EnumSet.of(PENDING, APPROVED);

    private final int code;

    ReviewStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ReviewStatus of(int code) {
        for (ReviewStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw new IllegalArgumentException("Trạng thái review không hợp lệ: " + code);
    }
}
