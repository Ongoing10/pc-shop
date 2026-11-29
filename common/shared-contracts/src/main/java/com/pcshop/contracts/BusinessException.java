package com.pcshop.contracts;

import com.pcshop.kernel.DomainException;

/**
 * Lỗi nghiệp vụ. Ném ở bất kỳ service nào; exception handler của từng framework
 * (common-webflux / common-quarkus) chuyển thành {@link ResponseData} với HTTP status của {@link ErrorCode}.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;

    /** Chi tiết đi kèm, trả ở trường {@code data} của response lỗi (vd danh sách dòng lỗi của API hàng loạt). */
    private final Object details;

    public BusinessException(ErrorCode code, String message) {
        this(code, message, null);
    }

    public BusinessException(ErrorCode code, String message, Object details) {
        super(message);
        this.code = code;
        this.details = details;
    }

    public ErrorCode code() {
        return code;
    }

    public Object details() {
        return details;
    }

    public static BusinessException notFound(String what, Object id) {
        return new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy " + what + ": " + id);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(ErrorCode.FORBIDDEN, message);
    }

    /** Lỗi từ domain (không biết HTTP) → mã lỗi chung; exception handler của hai framework dùng hàm này. */
    public static BusinessException from(DomainException ex) {
        ErrorCode code = switch (ex.kind()) {
            case RULE_VIOLATION -> ErrorCode.BAD_REQUEST;
            case NOT_FOUND -> ErrorCode.NOT_FOUND;
            case FORBIDDEN -> ErrorCode.FORBIDDEN;
            case CONFLICT -> ErrorCode.CONFLICT;
        };
        return new BusinessException(code, ex.getMessage());
    }
}
