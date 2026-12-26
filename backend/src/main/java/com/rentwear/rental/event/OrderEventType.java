package com.rentwear.rental.event;

/** Contract Iter3 3.13. Nhãn tiếng Việt ở frontend (utils/orders.js). */
public enum OrderEventType {
    CREATED,
    PAID,
    PAY_ON_PICKUP,
    /** Nhân viên thu tiền. */
    PAYMENT_CONFIRMED,
    PICKED_UP,
    ITEM_SWAPPED,
    REASSIGN_FAILED,
    ITEM_RETURNED,
    RETURNED,
    COMPLETED,
    CANCELLED,
    EXPIRED,
    OVERDUE,
    NO_SHOW,
    REFUND_PROCESSED,
    EXTRA_FEE_COLLECTED,
    EXTENDED,
    /** Đã trả tiền gia hạn nhưng không xếp được lịch. */
    EXTENSION_FAILED
}
