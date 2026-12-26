package com.rentwear.messaging.dto;

public record ChatProductResponse(
        Long id,
        String name,
        String slug,
        String thumbnailUrl,
        Long pricePerDay) {
}
