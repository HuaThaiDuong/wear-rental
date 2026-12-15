package com.rentwear.media.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Toàn bộ ảnh và video của sản phẩm, theo thứ tự hiển thị. [] = xóa hết. */
public record UpdateMediaRequest(
        @NotNull(message = "Thiếu danh sách ảnh/video")
        List<@NotNull(message = "Loại media không hợp lệ") @Valid MediaItemRequest> media) {
}
