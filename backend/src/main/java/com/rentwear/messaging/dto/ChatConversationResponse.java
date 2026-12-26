package com.rentwear.messaging.dto;

import java.util.List;

public record ChatConversationResponse(
        Long id,
        Long otherUserId,
        String otherUserName,
        List<ChatResponse> messages) {
}
