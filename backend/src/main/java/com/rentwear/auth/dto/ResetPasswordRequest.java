package com.rentwear.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Link không hợp lệ")
        @Size(max = 100, message = "Link không hợp lệ")
        String token,

        @NotNull(message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)[\\x21-\\x7E]{8,64}$",
                message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        String newPassword) {
}
