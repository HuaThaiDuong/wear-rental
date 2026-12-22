package com.rentwear.rental.ops.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/staff/orders/{id}/return và /return/preview (contract Iter3 5.3). settleNow chỉ có tác dụng khi lần trả
 * này hết bộ của đơn.
 */
public record ReturnRequest(
        @NotEmpty(message = "Chọn ít nhất 1 bộ để trả")
        List<@NotNull(message = "Chọn ít nhất 1 bộ để trả") @Valid ReturnLineRequest> items,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @Valid
        SettleNowRequest settleNow) {

    public ReturnRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
