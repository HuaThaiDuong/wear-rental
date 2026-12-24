package com.rentwear.voucher;

/** Cách tính giảm giá. DB có CHECK. */
public enum VoucherType {
    /** value là phần trăm (1–100), giảm tối đa maxDiscount. */
    PERCENT,
    /** value là số tiền giảm. */
    FIXED
}
