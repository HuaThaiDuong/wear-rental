package com.rentwear.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ChangePasswordRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu")
        String currentPassword,

        @NotNull(message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)[\\x21-\\x7E]{8,64}$",
                message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        String newPassword) {
}
