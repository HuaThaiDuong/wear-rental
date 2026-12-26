package com.rentwear.messaging.dto;

import java.time.Instant;

import com.rentwear.messaging.model.ChatMessageType;

public record ChatResponse(
        Long id,
        Long senderId,
        String senderName,
        String content,
        ChatMessageType type,
        ChatProductResponse product,
        boolean mine,
        Instant createdAt,
        Instant readAt) {
}
