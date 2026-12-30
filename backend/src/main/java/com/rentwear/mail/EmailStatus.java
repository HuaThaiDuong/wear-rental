package com.rentwear.mail;

/** Trạng thái một email trong hàng đợi. DB có CHECK. */
public enum EmailStatus {
    PENDING,
    SENT,
    /** Hỏng sau 5 lần gửi, hoặc địa chỉ sai. */
    FAILED
}
