package com.rentwear.rental.order.dto;

import java.time.Instant;

import com.rentwear.product.ProductSize;
import com.rentwear.rental.ReturnCondition;

/**
 * Một bộ trong đơn (contract 4). productName là tên lúc đặt; thumbnailUrl là ảnh chính hiện tại (có thể null).
 * returnedAt → inspectionNote: kết quả trả đồ (contract Iter3 4.1), null khi chưa trả.
 */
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
        Long rentalFee,
        Instant returnedAt,
        ReturnCondition returnCondition,
        Integer lateDays,
        Long lateFee,
        Long damageFee,
        String inspectionNote) {
}
