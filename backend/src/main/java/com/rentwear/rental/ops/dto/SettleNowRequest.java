package com.rentwear.rental.ops.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Hoàn cọc / thu thêm ngay tại quầy khi trả đủ bộ (contract Iter3 5.3). */
public record SettleNowRequest(
        @NotNull(message = "Hình thức thanh toán không hợp lệ")
        @Pattern(regexp = "CASH|BANK_TRANSFER", message = "Hình thức thanh toán không hợp lệ")
        String method,

        @Size(max = 100, message = "Mã giao dịch tối đa 100 ký tự")
        String reference) {

    public SettleNowRequest {
        reference = reference == null || reference.isBlank() ? null : reference.trim();
    }
}
