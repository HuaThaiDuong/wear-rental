package com.rentwear.rental;

/** Trạng thái đơn thuê (contract 3.3). Iter2 chỉ chuyển qua 4 trạng thái đầu. */
public enum RentalOrderStatus {
    PENDING_PAYMENT,
    EXPIRED,
    CONFIRMED,
    CANCELLED,
    PICKED_UP,
    RETURNED,
    COMPLETED
}
