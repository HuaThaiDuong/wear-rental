package com.rentwear.sizechart.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Thay toàn bộ bảng size của danh mục. rows rỗng: chỉ có lưu ý. Số đo và size trùng kiểm ở SizeChartService. */
public record SizeChartRequest(
        @Size(max = 500, message = "Lưu ý tối đa 500 ký tự")
        String note,

        // Thiếu hẳn rows thì báo lỗi, không hiểu là xóa hết bảng
        @NotNull(message = "Vui lòng nhập bảng size")
        @Size(max = 7, message = "Bảng size tối đa 7 dòng")
        List<@NotNull(message = "Vui lòng nhập bảng size") SizeChartRowDto> rows) {

    public SizeChartRequest {
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
