package com.rentwear.voucher.dto;

/** Tiền của đơn sau khi áp mã (contract Iter4 4.4). */
public record VoucherQuote(String code, String name, long rentalFee, long depositAmount, long discountAmount,
        long totalAmount) {
}
