package com.rentwear.rental.order.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** POST /api/me/orders (contract 7.1, ràng buộc ở 11). */
public record CheckoutRequest(
        @NotNull(message = "Chọn ít nhất 1 món để đặt")
        @Size(min = 1, max = 20, message = "Chọn ít nhất 1 món để đặt")
        List<@NotNull(message = "Chọn ít nhất 1 món để đặt") Long> cartItemIds,

        @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
        @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
        String customerName,

        @NotNull(message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        @Pattern(regexp = "^0[35789]\\d{8}$",
                message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        String customerPhone,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    // Id trùng thì gộp; trim tên, bỏ khoảng trắng và dấu chấm trong số điện thoại trước khi kiểm
    public CheckoutRequest {
        cartItemIds = cartItemIds == null ? null : cartItemIds.stream().distinct().toList();
        customerName = customerName == null || customerName.isBlank() ? null : customerName.trim();
        customerPhone = customerPhone == null ? null : customerPhone.replaceAll("[\\s.]", "");
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
