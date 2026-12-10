package com.rentwear.product.staff.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ProductStatusRequest(
        @NotNull(message = "Trạng thái không hợp lệ")
        @Pattern(regexp = "ACTIVE|HIDDEN", message = "Trạng thái không hợp lệ")
        String status) {
}
