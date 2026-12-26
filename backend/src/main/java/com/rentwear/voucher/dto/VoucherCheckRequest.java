package com.rentwear.voucher.dto;

import java.util.List;
import java.util.Locale;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /api/me/vouchers/check. cartItemIds như CheckoutRequest. */
public record VoucherCheckRequest(
        @NotNull(message = "Vui lòng nhập mã giảm giá")
        String code,

        @NotNull(message = "Chọn ít nhất 1 món để đặt")
        @Size(min = 1, max = 20, message = "Chọn ít nhất 1 món để đặt")
        List<@NotNull(message = "Chọn ít nhất 1 món để đặt") Long> cartItemIds) {

    public VoucherCheckRequest {
        code = normalizeCode(code);
        cartItemIds = cartItemIds == null ? null : cartItemIds.stream().distinct().toList();
    }

    /** Bỏ khoảng trắng đầu cuối, viết hoa; trống → null. Dùng cho mọi chỗ nhận mã. */
    public static String normalizeCode(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
