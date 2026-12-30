package com.rentwear.rental.extension;

/** Nhãn tiếng Việt ở frontend (utils/orders.js EXTENSION_STATUS). */
public enum ExtensionStatus {
    PENDING,
    APPLIED,
    EXPIRED,
    CANCELLED,
    /** Đã trả tiền nhưng không xếp được lịch, tiền chờ hoàn. */
    FAILED
}
