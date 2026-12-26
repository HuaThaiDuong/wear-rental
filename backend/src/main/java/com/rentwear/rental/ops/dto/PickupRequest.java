package com.rentwear.rental.ops.dto;

import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /api/staff/orders/{id}/pickup (contract Iter3 5.1). payment chỉ dùng cho đơn trả khi nhận đồ chưa thu tiền. */
public record PickupRequest(
        @NotNull(message = "Vui lòng kiểm tra giấy tờ của khách")
        @AssertTrue(message = "Vui lòng kiểm tra giấy tờ của khách")
        Boolean identityChecked,

        @Valid
        ConfirmPaymentRequest payment,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public PickupRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
