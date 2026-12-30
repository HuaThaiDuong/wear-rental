package com.rentwear.payment;

/** Mục đích của khoản tiền. DB có CHECK: ba mục đầu chỉ đi với CHARGE, ba mục sau chỉ đi với REFUND. */
public enum PaymentPurpose {
    RENTAL,
    /** Tiền gia hạn, luôn kèm Payment.extension. */
    EXTENSION,
    EXTRA_FEE,
    DEPOSIT_REFUND,
    CANCEL_REFUND,
    OVERPAY_REFUND
}
