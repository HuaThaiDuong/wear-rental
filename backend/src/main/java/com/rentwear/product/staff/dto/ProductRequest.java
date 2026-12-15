package com.rentwear.product.staff.dto;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body thêm/sửa sản phẩm (contract 4.3, ràng buộc mục 6). Bội số 1.000 và slug kiểm trong service.
 * imageUrls null: thêm thì chưa có ảnh, sửa thì giữ nguyên ảnh cũ.
 */
public record ProductRequest(
        @NotBlank(message = "Tên sản phẩm từ 3 đến 150 ký tự")
        @Size(min = 3, max = 150, message = "Tên sản phẩm từ 3 đến 150 ký tự")
        String name,

        @Size(max = 160, message = "Slug tối đa 160 ký tự")
        String slug,

        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
        String description,

        @NotNull(message = "Vui lòng chọn danh mục")
        Long categoryId,

        @NotNull(message = "Giá thuê từ 10.000đ đến 50.000.000đ, làm tròn nghìn")
        @Min(value = 10_000, message = "Giá thuê từ 10.000đ đến 50.000.000đ, làm tròn nghìn")
        @Max(value = 50_000_000, message = "Giá thuê từ 10.000đ đến 50.000.000đ, làm tròn nghìn")
        Long pricePerDay,

        @NotNull(message = "Tiền cọc từ 0 đến 200.000.000đ, làm tròn nghìn")
        @Min(value = 0, message = "Tiền cọc từ 0 đến 200.000.000đ, làm tròn nghìn")
        @Max(value = 200_000_000, message = "Tiền cọc từ 0 đến 200.000.000đ, làm tròn nghìn")
        Long depositAmount,

        // String + @Pattern để giá trị lạ ra VALIDATION_ERROR (enum lạ sẽ thành BAD_REQUEST lúc đọc JSON)
        @NotNull(message = "Trạng thái không hợp lệ")
        @Pattern(regexp = "ACTIVE|HIDDEN", message = "Trạng thái không hợp lệ")
        String status,

        @Size(max = 10, message = "Tối đa 10 dịp sử dụng")
        List<@NotNull(message = "Dịp sử dụng không hợp lệ") Long> occasionIds,

        @Size(max = 8, message = "Tối đa 8 link ảnh")
        List<@NotNull(message = "Link ảnh phải bắt đầu bằng http:// hoặc https://")
             @Size(max = 500, message = "Link ảnh tối đa 500 ký tự")
             @Pattern(regexp = "^https?://.+", message = "Link ảnh phải bắt đầu bằng http:// hoặc https://")
             String> imageUrls) {

    public ProductRequest {
        name = name == null || name.isBlank() ? null : name.trim();
        slug = slug == null || slug.isBlank() ? null : slug.trim();
        description = description == null || description.isBlank() ? null : description.trim();
        occasionIds = occasionIds == null ? List.of() : occasionIds;
    }
}
