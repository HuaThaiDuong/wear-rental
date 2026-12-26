package com.rentwear.review.dto;

import jakarta.validation.constraints.NotNull;

/** reason bắt buộc khi ẩn (kiểm ở ReviewService), bỏ qua khi hiện lại. */
public record ReviewVisibilityRequest(
        @NotNull(message = "Vui lòng chọn ẩn hoặc hiện")
        Boolean hidden,

        String reason) {

    public ReviewVisibilityRequest {
        reason = reason == null || reason.isBlank() ? null : reason.trim();
    }
}
