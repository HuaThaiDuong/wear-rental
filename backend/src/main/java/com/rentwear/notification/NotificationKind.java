package com.rentwear.notification;

/**
 * Sự kiện gửi cho khách, nhân viên (contract Iter4 3.4: ai nhận email, ai nhận chuông).
 * refId của AppNotifier.publish là mã đơn, trừ các dòng ghi khác.
 */
public enum NotificationKind {
    ORDER_CONFIRMED,
    ORDER_CANCELLED,
    RETURN_REMINDER,
    ORDER_OVERDUE,
    ORDER_RETURNED,
    /** refId: order_extensions.id */
    ORDER_EXTENDED,
    /** refId: order_extensions.id */
    EXTENSION_FAILED,
    /** refId: fitting_appointments.id */
    FITTING_BOOKED,
    /** Cửa hàng hủy. refId: fitting_appointments.id */
    FITTING_CANCELLED,
    /** Khách tự hủy. refId: fitting_appointments.id */
    FITTING_CANCELLED_BY_CUSTOMER
}
