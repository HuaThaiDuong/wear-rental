package com.rentwear.product.staff.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateItemsRequest(
        @NotNull(message = "Size không hợp lệ")
        @Pattern(regexp = "XS|S|M|L|XL|XXL|FREE", message = "Size không hợp lệ")
        String size,

        @Size(max = 30, message = "Màu tối đa 30 ký tự")
        String color,

        @NotNull(message = "Số lượng từ 1 đến 20")
        @Min(value = 1, message = "Số lượng từ 1 đến 20")
        @Max(value = 20, message = "Số lượng từ 1 đến 20")
        Integer quantity) {

    public CreateItemsRequest {
        color = color == null || color.isBlank() ? null : color.trim();
    }
}
