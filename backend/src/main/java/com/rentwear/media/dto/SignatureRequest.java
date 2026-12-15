package com.rentwear.media.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record SignatureRequest(
        @NotNull(message = "Thiếu sản phẩm")
        Long productId,

        @NotNull(message = "Loại file chỉ nhận image hoặc video")
        @Pattern(regexp = "image|video", message = "Loại file chỉ nhận image hoặc video")
        String resourceType) {
}
