package com.rentwear.product.staff.dto;

import java.time.Instant;

import com.rentwear.product.ProductStatus;

public record StaffProductRow(
        Long id,
        String slug,
        String name,
        Long categoryId,
        String categoryName,
        Long pricePerDay,
        Long depositAmount,
        ProductStatus status,
        String thumbnailUrl,
        int itemCount,
        int availableCount,
        Integer rentCount,
        Instant updatedAt) {
}
