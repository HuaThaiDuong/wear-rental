package com.rentwear.product.staff.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** RENTED qua được validation để service trả đúng 400 INVALID_ITEM_STATUS (contract 4.7). */
public record ItemStatusRequest(
        @NotNull(message = "Trạng thái không hợp lệ")
        @Pattern(regexp = "AVAILABLE|RENTED|CLEANING|REPAIR|RETIRED", message = "Trạng thái không hợp lệ")
        String status) {
}
