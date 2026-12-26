package com.rentwear.messaging.dto;

import jakarta.validation.constraints.Positive;

public record StartChatRequest(@Positive Long productId) {
}
