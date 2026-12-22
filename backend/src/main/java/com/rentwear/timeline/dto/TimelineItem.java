package com.rentwear.timeline.dto;

import java.util.List;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

/** Một bộ đồ và các thanh của nó, xếp theo ngày bắt đầu. */
public record TimelineItem(Long itemId, String code, Long productId, String productName, ProductSize size,
        String color, ProductItemStatus status, List<TimelineSegment> segments) {
}
