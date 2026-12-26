package com.rentwear.voucher.dto;

import jakarta.validation.constraints.NotNull;

public record VoucherActiveRequest(
        @NotNull(message = "Vui lòng chọn bật hoặc tắt mã")
        Boolean active) {
}
