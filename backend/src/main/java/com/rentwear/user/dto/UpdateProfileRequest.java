package com.rentwear.user.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
        @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
        String fullName,

        @NotNull(message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        @Pattern(regexp = "^0[35789]\\d{8}$",
                message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        String phone,

        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address,

        @Valid
        MeasurementsDto measurements) {

    public UpdateProfileRequest {
        fullName = fullName == null || fullName.isBlank() ? null : fullName.trim();
    }
}
