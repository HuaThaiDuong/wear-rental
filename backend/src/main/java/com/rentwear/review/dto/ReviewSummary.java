package com.rentwear.review.dto;

import java.util.Map;

/** Điểm chung của sản phẩm, không tính đánh giá bị ẩn. average null khi chưa có đánh giá; stars đủ 5 mức. */
public record ReviewSummary(Double average, long count, Map<Integer, Long> stars) {
}
