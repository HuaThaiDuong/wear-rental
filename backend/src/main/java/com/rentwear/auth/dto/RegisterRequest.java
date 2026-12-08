package com.rentwear.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
        @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
        String fullName,

        @NotNull(message = "Email không hợp lệ")
        @Size(max = 255, message = "Email không hợp lệ")
        @Pattern(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Email không hợp lệ")
        String email,

        @NotNull(message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        @Pattern(regexp = "^0[35789]\\d{8}$",
                message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        String phone,

        @NotNull(message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)[\\x21-\\x7E]{8,64}$",
                message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        String password) {

    // Trim trước khi kiểm độ dài, để " a" không lọt qua quy tắc 2 ký tự
    public RegisterRequest {
        fullName = fullName == null || fullName.isBlank() ? null : fullName.trim();
    }
}
