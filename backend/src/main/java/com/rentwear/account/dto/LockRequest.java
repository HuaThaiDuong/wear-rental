package com.rentwear.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LockRequest(
        @NotNull(message = "Vui lòng ghi lý do khóa (3–255 ký tự)")
        @Size(min = 3, max = 255, message = "Vui lòng ghi lý do khóa (3–255 ký tự)")
        String reason) {

    public LockRequest {
        reason = reason == null ? null : reason.trim();
    }
}
