package com.rentwear.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Quy tắc như RegisterRequest; password null/trống thì sinh mật khẩu tạm. SĐT không bắt buộc với nhân viên. */
public record CreateAccountRequest(
        @NotNull(message = "Email không hợp lệ")
        @Size(max = 255, message = "Email không hợp lệ")
        @Pattern(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Email không hợp lệ")
        String email,

        @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
        @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
        String fullName,

        @Pattern(regexp = "^0[35789]\\d{8}$",
                message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        String phone,

        // Chuỗi thay vì enum Role: CUSTOMER hay giá trị lạ đều nhận cùng một message
        @NotNull(message = "Vai trò không hợp lệ")
        @Pattern(regexp = "STAFF|ADMIN", message = "Vai trò không hợp lệ")
        String role,

        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)[\\x21-\\x7E]{8,64}$",
                message = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng")
        String password) {

    public CreateAccountRequest {
        fullName = fullName == null || fullName.isBlank() ? null : fullName.trim();
        phone = phone == null || phone.isBlank() ? null : phone.trim();
        password = password == null || password.isEmpty() ? null : password;
    }
}
