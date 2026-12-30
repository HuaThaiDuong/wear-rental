package com.rentwear.payment.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** POST /api/admin/payments/{id}/process; ràng buộc như ConfirmPaymentRequest. */
public record ProcessPaymentRequest(
        @NotNull(message = "Hình thức thanh toán không hợp lệ")
        @Pattern(regexp = "CASH|BANK_TRANSFER", message = "Hình thức thanh toán không hợp lệ")
        String method,

        @Size(max = 100, message = "Mã giao dịch tối đa 100 ký tự")
        String reference,

        @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
        String note) {

    public ProcessPaymentRequest {
        reference = reference == null || reference.isBlank() ? null : reference.trim();
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
