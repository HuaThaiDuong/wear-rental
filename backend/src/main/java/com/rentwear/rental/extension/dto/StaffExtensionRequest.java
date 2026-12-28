package com.rentwear.rental.extension.dto;

import java.time.LocalDate;

import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** POST /api/staff/orders/{id}/extensions (contract Iter4 5.6): thu tiền tại quầy trong cùng request. */
public record StaffExtensionRequest(
        @NotNull(message = "Vui lòng chọn ngày trả mới")
        LocalDate newEndDate,

        @NotNull(message = "Hình thức thanh toán không hợp lệ")
        @Valid
        ConfirmPaymentRequest payment) {
}
