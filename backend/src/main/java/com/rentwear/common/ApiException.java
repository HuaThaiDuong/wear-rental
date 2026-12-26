package com.rentwear.common;

import org.springframework.http.HttpStatus;

/**
 * Ném lỗi này trong Service, GlobalExceptionHandler sẽ đổi thành ErrorResponse.
 * Ví dụ: throw ApiException.notFound("Không tìm thấy sản phẩm");
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Long retryAfterSeconds;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null);
    }

    private ApiException(HttpStatus status, String code, String message, Long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    /** Lỗi 429, message có thêm ", thử lại sau N phút" (làm tròn lên). */
    public static ApiException tooManyRequests(String code, String reason, long retryAfterSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, code,
                reason + ", thử lại sau " + Math.max(1, Math.ceilDiv(retryAfterSeconds, 60)) + " phút", retryAfterSeconds);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    /** Chỉ có ở lỗi 429, còn lại null. */
    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
