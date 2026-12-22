package com.rentwear.rental.ops.dto;

import java.time.LocalDate;
import java.util.List;

import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * POST /api/staff/walk-in-orders (contract Iter3 5.4, ràng buộc ở 7). Ngày kiểm ở RentalDates.validateWalkIn;
 * itemIds khớp số lượng, không trùng và identityChecked (bắt buộc true khi pickupNow) kiểm ở WalkInService.
 */
public record WalkInRequest(
        @NotNull(message = "Vui lòng nhập thông tin khách")
        @Valid
        Customer customer,

        LocalDate startDate,

        LocalDate endDate,

        @NotNull(message = "Chọn từ 1 đến 10 món")
        @Size(min = 1, max = 10, message = "Chọn từ 1 đến 10 món")
        List<@NotNull(message = "Chọn từ 1 đến 10 món") @Valid Line> items,

        @NotNull(message = "Hình thức thanh toán không hợp lệ")
        @Valid
        ConfirmPaymentRequest payment,

        Boolean pickupNow,

        Boolean identityChecked,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {

    public WalkInRequest {
        pickupNow = Boolean.TRUE.equals(pickupNow);
        identityChecked = Boolean.TRUE.equals(identityChecked);
        note = note == null || note.isBlank() ? null : note.trim();
    }

    /** userId null: khách không chọn từ danh sách tài khoản, tự gắn theo SĐT nếu trùng đúng một tài khoản. */
    public record Customer(
            Long userId,

            @NotBlank(message = "Họ tên từ 2 đến 100 ký tự")
            @Size(min = 2, max = 100, message = "Họ tên từ 2 đến 100 ký tự")
            String name,

            @NotNull(message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
            @Pattern(regexp = "^0[35789]\\d{8}$",
                    message = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)")
            String phone,

            @Size(max = 255, message = "Email không hợp lệ")
            @Pattern(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Email không hợp lệ")
            String email) {

        // Như CheckoutRequest: trim tên, bỏ khoảng trắng và dấu chấm trong số điện thoại trước khi kiểm
        public Customer {
            name = name == null || name.isBlank() ? null : name.trim();
            phone = phone == null ? null : phone.replaceAll("[\\s.]", "");
            email = email == null || email.isBlank() ? null : email.trim();
        }
    }

    /** itemIds null (hoặc rỗng): hệ thống tự chọn bộ; có thì là các bộ nhân viên quét tem, đúng quantity bộ. */
    public record Line(
            @NotNull(message = "Vui lòng chọn sản phẩm")
            Long productId,

            @NotNull(message = "Size không hợp lệ")
            @Pattern(regexp = "XS|S|M|L|XL|XXL|FREE", message = "Size không hợp lệ")
            String size,

            @Size(max = 30, message = "Màu tối đa 30 ký tự")
            String color,

            @NotNull(message = "Số lượng từ 1 đến 5")
            @Min(value = 1, message = "Số lượng từ 1 đến 5")
            @Max(value = 5, message = "Số lượng từ 1 đến 5")
            Integer quantity,

            List<@NotNull(message = "Số bộ chọn không khớp số lượng") Long> itemIds) {

        public Line {
            color = color == null || color.isBlank() ? null : color.trim();
            itemIds = itemIds == null || itemIds.isEmpty() ? null : itemIds;
        }
    }
}
