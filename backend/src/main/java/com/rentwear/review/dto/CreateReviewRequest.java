package com.rentwear.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReviewRequest(
        @NotNull(message = "Vui lòng chọn sản phẩm")
        Long productId,

        @NotNull(message = "Chọn từ 1 đến 5 sao")
        @Min(value = 1, message = "Chọn từ 1 đến 5 sao")
        @Max(value = 5, message = "Chọn từ 1 đến 5 sao")
        Integer rating,

        @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự")
        String content) {

    public CreateReviewRequest {
        content = content == null || content.isBlank() ? null : content.trim();
    }
}
