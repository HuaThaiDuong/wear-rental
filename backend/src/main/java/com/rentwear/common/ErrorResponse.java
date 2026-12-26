package com.rentwear.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Định dạng lỗi chung cho mọi API (theo API contract):
 * { "code": "NOT_FOUND", "message": "Không tìm thấy sản phẩm" }
 * Riêng lỗi 429 có thêm retryAfterSeconds.
 */
public record ErrorResponse(String code, String message,
        @JsonInclude(JsonInclude.Include.NON_NULL) Long retryAfterSeconds) {

    public ErrorResponse(String code, String message) {
        this(code, message, null);
    }
}
