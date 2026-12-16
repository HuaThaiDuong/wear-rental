package com.rentwear.rental.order.dto;

import com.rentwear.product.ProductSize;

/** Một bộ trong đơn (contract 4). productName là tên lúc đặt; thumbnailUrl là ảnh chính hiện tại (có thể null). */
public record OrderItemDto(
        Long id,
        Long productId,
        String productSlug,
        String productName,
        String thumbnailUrl,
        ProductSize size,
        String color,
        Long pricePerDay,
        Long depositAmount,
        Long rentalFee) {
}
