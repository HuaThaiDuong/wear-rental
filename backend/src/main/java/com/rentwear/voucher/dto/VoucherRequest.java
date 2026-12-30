package com.rentwear.voucher.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * POST và PUT /api/admin/vouchers (contract Iter4 7). PUT bỏ qua code nên code kiểm ở AdminVoucherService.create;
 * value, maxDiscount theo loại mã và khoảng ngày cũng kiểm ở service.
 */
public record VoucherRequest(
        String code,

        @NotNull(message = "Tên mã từ 3 đến 100 ký tự")
        @Size(min = 3, max = 100, message = "Tên mã từ 3 đến 100 ký tự")
        String name,

        // String + @Pattern để giá trị lạ ra VALIDATION_ERROR (như ProductRequest.status)
        @NotNull(message = "Loại mã không hợp lệ")
        @Pattern(regexp = "PERCENT|FIXED", message = "Loại mã không hợp lệ")
        String type,

        @NotNull(message = "Vui lòng nhập mức giảm")
        Long value,

        Long maxDiscount,

        @NotNull(message = "Tiền thuê tối thiểu không hợp lệ")
        @Min(value = 0, message = "Tiền thuê tối thiểu không hợp lệ")
        @Max(value = 100_000_000, message = "Tiền thuê tối thiểu không hợp lệ")
        Long minRentalFee,

        @Min(value = 1, message = "Giới hạn lượt dùng từ 1 đến 100.000")
        @Max(value = 100_000, message = "Giới hạn lượt dùng từ 1 đến 100.000")
        Integer usageLimit,

        @NotNull(message = "Số lượt mỗi khách từ 1 đến 100")
        @Min(value = 1, message = "Số lượt mỗi khách từ 1 đến 100")
        @Max(value = 100, message = "Số lượt mỗi khách từ 1 đến 100")
        Integer perUserLimit,

        @NotNull(message = "Khoảng ngày không hợp lệ")
        LocalDate startDate,

        @NotNull(message = "Khoảng ngày không hợp lệ")
        LocalDate endDate,

        // PUT thay toàn bộ: thiếu thì báo lỗi, không tự đổi mã riêng thành công khai hay bật lại mã đã tắt
        @NotNull(message = "Vui lòng chọn mã công khai hoặc riêng")
        Boolean isPublic,

        @NotNull(message = "Vui lòng chọn bật hoặc tắt mã")
        Boolean active) {

    public VoucherRequest {
        code = VoucherCheckRequest.normalizeCode(code);
        name = name == null ? null : name.trim();
    }
}
