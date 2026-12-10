package com.rentwear.category.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body thêm/sửa danh mục (contract mục 5, ràng buộc mục 6). Slug rỗng: thêm thì sinh từ tên, sửa thì giữ cũ. */
public record CategoryRequest(
        @NotBlank(message = "Tên từ 2 đến 80 ký tự")
        @Size(min = 2, max = 80, message = "Tên từ 2 đến 80 ký tự")
        String name,

        @Size(max = 80, message = "Slug tối đa 80 ký tự")
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang")
        String slug,

        @Size(max = 255, message = "Mô tả tối đa 255 ký tự")
        String description,

        @Size(max = 500, message = "Link icon tối đa 500 ký tự")
        @Pattern(regexp = "^https?://.+", message = "Link icon phải bắt đầu bằng http:// hoặc https://")
        String iconUrl,

        @Min(value = 0, message = "Thứ tự từ 0 đến 999")
        @Max(value = 999, message = "Thứ tự từ 0 đến 999")
        Integer sortOrder) {

    public CategoryRequest {
        name = name == null || name.isBlank() ? null : name.trim();
        slug = slug == null || slug.isBlank() ? null : slug.trim();
        description = description == null || description.isBlank() ? null : description.trim();
        iconUrl = iconUrl == null || iconUrl.isBlank() ? null : iconUrl.trim();
        sortOrder = sortOrder == null ? 0 : sortOrder;
    }
}
