package com.rentwear.maintenance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record CompleteTicketRequest(
        @Min(value = 0, message = "Chi phí không hợp lệ")
        @Max(value = 100_000_000, message = "Chi phí không hợp lệ")
        Long cost,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public CompleteTicketRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
