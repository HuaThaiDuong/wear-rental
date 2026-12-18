package com.rentwear.rental.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** PATCH /api/me/cart/{id}. Đổi ngày thì xóa rồi thêm lại. */
public record UpdateCartItemRequest(
        @NotNull(message = "Số lượng từ 1 đến 5")
        @Min(value = 1, message = "Số lượng từ 1 đến 5")
        @Max(value = 5, message = "Số lượng từ 1 đến 5")
        Integer quantity) {
}
