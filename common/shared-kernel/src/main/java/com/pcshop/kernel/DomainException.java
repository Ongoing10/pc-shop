package com.pcshop.kernel;

/**
 * Vi phạm quy tắc nghiệp vụ, ném từ domain (aggregate, value object, domain service).
 * Domain không biết HTTP: {@link Kind} chỉ nói loại vi phạm; common-webflux / common-quarkus đổi sang ErrorCode + envelope.
 */
public class DomainException extends RuntimeException {

    public enum Kind {
        /** Thao tác trái quy tắc (chuyển trạng thái sai, giá trị không hợp lệ...) → 400. */
        RULE_VIOLATION,
        /** Không tìm thấy đối tượng được tham chiếu → 404. */
        NOT_FOUND,
        /** Không phải chủ sở hữu → 403. */
        FORBIDDEN,
        /** Xung đột với trạng thái hiện tại (trùng mã, đã bị thay đổi) → 409. */
        CONFLICT
    }

    private final Kind kind;

    public DomainException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static DomainException rule(String message) {
        return new DomainException(Kind.RULE_VIOLATION, message);
    }

    public static DomainException forbidden(String message) {
        return new DomainException(Kind.FORBIDDEN, message);
    }

    public static DomainException notFound(String what, Object id) {
        return new DomainException(Kind.NOT_FOUND, "Không tìm thấy " + what + ": " + id);
    }

    public static DomainException conflict(String message) {
        return new DomainException(Kind.CONFLICT, message);
    }
}
