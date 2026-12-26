package com.rentwear.voucher.dto;

/** Mã gợi ý ở trang đặt thuê. applicable = false: discountAmount là 0, reason nói vì sao. */
public record VoucherOption(String code, String name, long discountAmount, boolean applicable, String reason) {
}
