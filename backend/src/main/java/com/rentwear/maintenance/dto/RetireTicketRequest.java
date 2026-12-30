package com.rentwear.maintenance.dto;

import jakarta.validation.constraints.Size;

public record RetireTicketRequest(
        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public RetireTicketRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
