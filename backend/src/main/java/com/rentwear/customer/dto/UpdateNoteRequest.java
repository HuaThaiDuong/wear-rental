package com.rentwear.customer.dto;

import jakarta.validation.constraints.Size;

/** note null hoặc trống: xóa ghi chú. */
public record UpdateNoteRequest(
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String note) {

    public UpdateNoteRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
