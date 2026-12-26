package com.rentwear.rental.ops.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Một bộ khách trả. damageFee chỉ dùng khi DAMAGED, khoảng cho phép kiểm ở ReturnCalculator. */
public record ReturnLineRequest(
        @NotNull(message = "Chọn ít nhất 1 bộ để trả")
        Long lineId,

        @NotNull(message = "Tình trạng không hợp lệ")
        @Pattern(regexp = "GOOD|DIRTY|DAMAGED|LOST", message = "Tình trạng không hợp lệ")
        String condition,

        Long damageFee,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public ReturnLineRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
