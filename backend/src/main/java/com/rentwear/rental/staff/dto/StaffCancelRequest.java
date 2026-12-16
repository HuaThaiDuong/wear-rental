package com.rentwear.rental.staff.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /api/staff/orders/{id}/cancel (contract 9.4). reason bắt buộc, trim, 3–255 ký tự. */
public record StaffCancelRequest(
        @NotNull(message = "Vui lòng ghi lý do hủy (3–255 ký tự)")
        @Size(min = 3, max = 255, message = "Vui lòng ghi lý do hủy (3–255 ký tự)")
        String reason) {

    public StaffCancelRequest {
        reason = reason == null ? null : reason.trim();
    }
}
