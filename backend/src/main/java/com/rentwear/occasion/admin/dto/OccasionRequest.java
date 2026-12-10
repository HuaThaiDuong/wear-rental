package com.rentwear.occasion.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body thêm/sửa dịp (contract mục 5, ràng buộc mục 6). Slug rỗng: thêm thì sinh từ tên, sửa thì giữ cũ. */
public record OccasionRequest(
        @NotBlank(message = "Tên từ 2 đến 80 ký tự")
        @Size(min = 2, max = 80, message = "Tên từ 2 đến 80 ký tự")
        String name,

        @Size(max = 80, message = "Slug tối đa 80 ký tự")
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang")
        String slug,

        @Size(max = 255, message = "Mô tả tối đa 255 ký tự")
        String description,

        @Min(value = 0, message = "Thứ tự từ 0 đến 999")
        @Max(value = 999, message = "Thứ tự từ 0 đến 999")
        Integer sortOrder) {

    public OccasionRequest {
        name = name == null || name.isBlank() ? null : name.trim();
        slug = slug == null || slug.isBlank() ? null : slug.trim();
        description = description == null || description.isBlank() ? null : description.trim();
        sortOrder = sortOrder == null ? 0 : sortOrder;
    }
}
