package com.rentwear.policy.admin.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateSettingRequest(@NotNull(message = "Vui lòng nhập giá trị") Long value) {
}
