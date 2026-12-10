package com.rentwear.occasion.admin.dto;

import com.rentwear.occasion.Occasion;

/** productCount tính cả sản phẩm HIDDEN. */
public record AdminOccasionDto(Long id, String name, String slug, String description, Integer sortOrder,
        long productCount) {

    public static AdminOccasionDto of(Occasion o, long productCount) {
        return new AdminOccasionDto(o.getId(), o.getName(), o.getSlug(), o.getDescription(), o.getSortOrder(),
                productCount);
    }
}
