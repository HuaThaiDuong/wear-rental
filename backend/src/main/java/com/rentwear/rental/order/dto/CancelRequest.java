package com.rentwear.rental.order.dto;

import jakarta.validation.constraints.Size;

/** POST /api/me/orders/{id}/cancel. reason không bắt buộc. */
public record CancelRequest(
        @Size(max = 255, message = "Lý do tối đa 255 ký tự")
        String reason) {

    public CancelRequest {
        reason = reason == null || reason.isBlank() ? null : reason.trim();
    }
}
