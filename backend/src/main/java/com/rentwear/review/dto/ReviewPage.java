package com.rentwear.review.dto;

import java.util.List;

import com.rentwear.common.PageResponse;

/** PageResponse thêm summary: mọi đánh giá của sản phẩm, không riêng trang này. */
public record ReviewPage(List<ReviewDto> items, int page, int limit, long totalItems, int totalPages,
        ReviewSummary summary) {

    public static ReviewPage of(PageResponse<ReviewDto> p, ReviewSummary summary) {
        return new ReviewPage(p.items(), p.page(), p.limit(), p.totalItems(), p.totalPages(), summary);
    }
}
