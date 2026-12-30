package com.rentwear.messaging.dto;

import java.time.Instant;

/** Một hội thoại trong danh sách của nhân viên. unreadCount: số tin khách mà cửa hàng chưa đọc. */
public record ChatRow(
        Long id,
        Long customerId,
        String customerName,
        String customerPhone,
        String lastMessage,
        boolean lastFromStore,
        String lastProductName,
        Instant lastMessageAt,
        long unreadCount) {
}
