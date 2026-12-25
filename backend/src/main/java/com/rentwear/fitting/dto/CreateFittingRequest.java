package com.rentwear.fitting.dto;

import java.time.LocalDate;
import java.util.List;

import com.rentwear.product.ProductSize;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Tên, SĐT, ghi chú như CheckoutRequest. Khung giờ và sản phẩm trùng kiểm ở FittingService. */
public record CreateFittingRequest(
        @NotNull(message = "Vui lòng chọn ngày thử")
        LocalDate date,

        @NotNull(message = "Vui lòng chọn giờ thử")
        Integer hour,

        @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
        @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
        String customerName,

        @NotNull(message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        @Pattern(regexp = "^0[35789]\\d{8}$",
                message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
        String customerPhone,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note,

        @NotNull(message = "Chọn từ 1 đến 5 sản phẩm để thử")
        @Size(min = 1, max = 5, message = "Chọn từ 1 đến 5 sản phẩm để thử")
        List<@NotNull(message = "Chọn từ 1 đến 5 sản phẩm để thử") @Valid Item> items) {

    /** size null: thử nhiều size. */
    public record Item(
            @NotNull(message = "Vui lòng chọn sản phẩm")
            Long productId,

            ProductSize size) {
    }

    public CreateFittingRequest {
        customerName = customerName == null || customerName.isBlank() ? null : customerName.trim();
        customerPhone = customerPhone == null ? null : customerPhone.replaceAll("[\\s.]", "");
        note = note == null || note.isBlank() ? null : note.trim();
    }
}
