package com.rentwear.inventory.dto;

import java.util.Map;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductStatus;

/**
 * Một sản phẩm trong GET /api/staff/items/products. Chỉ matchedItems tính theo bộ lọc; totalItems, statusCounts
 * (đủ mọi trạng thái, kể cả 0) và bookedItems (số bộ có lịch giữ từ hôm nay) tính trên mọi bộ của sản phẩm.
 */
public record InventoryProductRow(Long productId, String productName, String productSlug, ProductStatus productStatus,
        String thumbnailUrl, int totalItems, int matchedItems, Map<ProductItemStatus, Integer> statusCounts,
        int bookedItems) {
}
