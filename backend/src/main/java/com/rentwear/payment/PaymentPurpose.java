package com.rentwear.payment;

/** Mục đích của khoản tiền. DB có CHECK: hai mục đầu chỉ đi với CHARGE, ba mục sau chỉ đi với REFUND. */
public enum PaymentPurpose {
    RENTAL,
    EXTRA_FEE,
    DEPOSIT_REFUND,
    CANCEL_REFUND,
    OVERPAY_REFUND
}
