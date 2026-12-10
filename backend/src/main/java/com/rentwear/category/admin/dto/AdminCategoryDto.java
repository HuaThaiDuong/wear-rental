package com.rentwear.category.admin.dto;

import com.rentwear.category.Category;

/** productCount tính cả sản phẩm HIDDEN. */
public record AdminCategoryDto(Long id, String name, String slug, String description, String iconUrl,
        Integer sortOrder, long productCount) {

    public static AdminCategoryDto of(Category c, long productCount) {
        return new AdminCategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(), c.getIconUrl(),
                c.getSortOrder(), productCount);
    }
}
