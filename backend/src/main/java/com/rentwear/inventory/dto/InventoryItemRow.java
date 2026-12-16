package com.rentwear.inventory.dto;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;

/** Một bộ đồ trong GET /api/staff/items (contract iter2 10.2). booking null: không có lịch giữ từ hôm nay. */
public record InventoryItemRow(Long id, String code, ProductSize size, String color, ProductItemStatus status,
        Long productId, String productName, String productSlug, ProductStatus productStatus,
        String thumbnailUrl, BookingDto booking, int upcomingCount) {
}
