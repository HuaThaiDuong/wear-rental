package com.rentwear.review.dto;

import java.time.Instant;

/** Đánh giá hiện công khai: không có email, SĐT, mã đơn; tên đã rút gọn. sizes: "M, L". */
public record ReviewDto(Long id, int rating, String content, String authorName, String sizes, Instant createdAt) {
}
