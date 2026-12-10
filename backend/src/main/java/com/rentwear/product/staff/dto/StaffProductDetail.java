package com.rentwear.product.staff.dto;

import java.time.Instant;
import java.util.List;

import com.rentwear.occasion.Occasion;
import com.rentwear.product.Product;
import com.rentwear.product.ProductStatus;

public record StaffProductDetail(
        Long id,
        String slug,
        String name,
        String description,
        Long categoryId,
        String categoryName,
        Long pricePerDay,
        Long depositAmount,
        ProductStatus status,
        Integer rentCount,
        List<Long> occasionIds,
        List<String> imageUrls,
        List<ItemDto> items,
        Instant createdAt,
        Instant updatedAt) {

    public static StaffProductDetail of(Product p, List<String> imageUrls, List<ItemDto> items) {
        return new StaffProductDetail(p.getId(), p.getSlug(), p.getName(), p.getDescription(),
                p.getCategory().getId(), p.getCategory().getName(),
                p.getPricePerDay(), p.getDepositAmount(), p.getStatus(), p.getRentCount(),
                p.getOccasions().stream().map(Occasion::getId).sorted().toList(),
                imageUrls, items, p.getCreatedAt(), p.getUpdatedAt());
    }
}
