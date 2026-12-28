package com.rentwear.rental.extension.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** POST /api/me/orders/{id}/extensions (contract Iter4 5.6). */
public record ExtensionRequest(
        @NotNull(message = "Vui lòng chọn ngày trả mới")
        LocalDate newEndDate) {
}
