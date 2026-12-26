package com.rentwear.messaging.dto;

import java.time.Instant;

public record ChatConversationSummaryResponse(
        Long id,
        Long otherUserId,
        String otherUserName,
        Long productId,
        String productName,
        String productSlug,
        String lastMessage,
        Instant lastMessageAt,
        long unreadCount) {
}
