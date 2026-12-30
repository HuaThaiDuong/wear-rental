package com.rentwear.messaging.dto;

import jakarta.validation.constraints.NotNull;

public record ReadRequest(@NotNull(message = "Thiếu lastMessageId") Long lastMessageId) {
}
