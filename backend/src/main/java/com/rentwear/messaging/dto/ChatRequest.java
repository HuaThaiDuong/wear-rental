package com.rentwear.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** productId: sản phẩm khách đính kèm, tùy chọn. Tin của cửa hàng bỏ qua trường này. */
public record ChatRequest(
        @NotBlank(message = "Tin nhắn từ 1 đến 2000 ký tự")
        @Size(max = 2000, message = "Tin nhắn từ 1 đến 2000 ký tự")
        String content,
        Long productId) {

    // Bỏ khoảng trắng hai đầu trước khi kiểm độ dài. Postgres không nhận ký tự 0
    public ChatRequest {
        content = content == null ? null : content.replace("\0", "").strip();
    }
}
