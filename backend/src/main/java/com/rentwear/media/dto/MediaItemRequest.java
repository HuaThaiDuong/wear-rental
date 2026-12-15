package com.rentwear.media.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MediaItemRequest(
        // String + @Pattern để giá trị lạ ra VALIDATION_ERROR (như ProductRequest.status)
        @NotNull(message = "Loại media không hợp lệ")
        @Pattern(regexp = "IMAGE|VIDEO", message = "Loại media không hợp lệ")
        String type,

        @NotNull(message = "Link phải bắt đầu bằng http:// hoặc https://")
        @Size(max = 500, message = "Link tối đa 500 ký tự")
        @Pattern(regexp = "^https?://.+", message = "Link phải bắt đầu bằng http:// hoặc https://")
        String url) {

    public MediaItemRequest {
        url = url == null ? null : url.trim();
    }
}
