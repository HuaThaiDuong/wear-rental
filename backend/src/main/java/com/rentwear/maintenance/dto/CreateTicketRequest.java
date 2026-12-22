package com.rentwear.maintenance.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** dueDate null: tự lấy ngày nhận của lịch giữ kế tiếp. */
public record CreateTicketRequest(
        @NotNull(message = "Vui lòng chọn bộ đồ")
        Long itemId,

        @NotNull(message = "Loại phiếu không hợp lệ")
        @Pattern(regexp = "CLEANING|REPAIR", message = "Loại phiếu không hợp lệ")
        String type,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        LocalDate dueDate) {

    public CreateTicketRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
