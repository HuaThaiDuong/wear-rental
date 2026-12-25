package com.rentwear.review.dto;

import java.time.Instant;

import com.rentwear.review.Review;

/** Một sản phẩm trong đơn của khách và đánh giá của họ (null: chưa viết). */
public record OrderReviewLine(Long productId, String productSlug, String productName, String thumbnailUrl,
        boolean canReview, Written review) {

    /** hidden: admin đã ẩn, chỉ người viết còn thấy. */
    public record Written(Long id, int rating, String content, boolean hidden, Instant createdAt) {

        public static Written from(Review r) {
            return r == null ? null
                    : new Written(r.getId(), r.getRating(), r.getContent(), r.isHidden(), r.getCreatedAt());
        }
    }
}
