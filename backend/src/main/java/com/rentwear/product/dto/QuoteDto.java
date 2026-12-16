package com.rentwear.product.dto;

/** GET /api/products/{slug}/quote (contract iter2 5.3). freeCount: số bộ trống suốt cả khoảng. */
public record QuoteDto(boolean available, int freeCount, int quantity, int rentalDays, Long pricePerDay,
        Long rentalFee, Long depositAmount, Long totalAmount) {
}
