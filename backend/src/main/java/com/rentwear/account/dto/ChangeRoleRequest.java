package com.rentwear.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ChangeRoleRequest(
        @NotNull(message = "Vai trò không hợp lệ")
        @Pattern(regexp = "CUSTOMER|STAFF|ADMIN", message = "Vai trò không hợp lệ")
        String role) {
}
