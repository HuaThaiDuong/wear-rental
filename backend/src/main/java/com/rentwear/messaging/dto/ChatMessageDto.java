package com.rentwear.messaging.dto;

import java.time.Instant;

import com.rentwear.messaging.model.ChatMessageType;

/** Khách xem thì senderName của tin cửa hàng là "RentWear", không có thông tin nào khác về nhân viên. */
public record ChatMessageDto(
        Long id,
        boolean fromStore,
        String senderName,
        String content,
        ChatMessageType type,
        ChatProductResponse product,
        Instant createdAt) {
}
