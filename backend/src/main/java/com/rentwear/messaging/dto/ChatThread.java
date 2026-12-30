package com.rentwear.messaging.dto;

import java.util.List;

/** messages: cũ trước. otherLastReadId: phía bên kia đã đọc tới tin nào. Chưa có hội thoại: conversationId null. */
public record ChatThread(
        Long conversationId,
        Long customerId,
        String customerName,
        long otherLastReadId,
        boolean hasOlder,
        List<ChatMessageDto> messages) {
}
