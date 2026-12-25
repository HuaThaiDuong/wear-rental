package com.rentwear.review.dto;

import java.time.Instant;

import com.rentwear.rental.OrderCodes;
import com.rentwear.review.Review;

public record AdminReviewRow(Long id, Long productId, String productName, String productSlug, Long orderId,
        String orderCode, String customerName, int rating, String content, boolean hidden, String hiddenReason,
        String hiddenByName, Instant createdAt) {

    /** Gọi trong transaction: các quan hệ kiểu LAZY. */
    public static AdminReviewRow from(Review r) {
        Long orderId = r.getOrder().getId();
        return new AdminReviewRow(r.getId(), r.getProduct().getId(), r.getProduct().getName(),
                r.getProduct().getSlug(), orderId, OrderCodes.format(orderId), r.getUser().getFullName(),
                r.getRating(), r.getContent(), r.isHidden(), r.getHiddenReason(),
                r.getHiddenBy() == null ? null : r.getHiddenBy().getFullName(), r.getCreatedAt());
    }
}
