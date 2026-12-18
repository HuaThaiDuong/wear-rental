package com.rentwear.rental.cart.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** POST /api/me/cart (contract 6, ràng buộc ở 11). Quy tắc ngày (3.1) kiểm ở service. */
public record AddCartItemRequest(
        @NotNull(message = "Vui lòng chọn sản phẩm")
        Long productId,

        @NotNull(message = "Size không hợp lệ")
        @Pattern(regexp = "XS|S|M|L|XL|XXL|FREE", message = "Size không hợp lệ")
        String size,

        @Size(max = 30, message = "Màu tối đa 30 ký tự")
        String color,

        @NotNull(message = "Vui lòng chọn ngày nhận")
        LocalDate startDate,

        @NotNull(message = "Vui lòng chọn ngày trả")
        LocalDate endDate,

        @NotNull(message = "Số lượng từ 1 đến 5")
        @Min(value = 1, message = "Số lượng từ 1 đến 5")
        @Max(value = 5, message = "Số lượng từ 1 đến 5")
        Integer quantity) {

    public AddCartItemRequest {
        color = color == null || color.isBlank() ? null : color.trim();
    }
}
