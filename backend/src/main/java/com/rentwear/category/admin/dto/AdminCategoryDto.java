package com.rentwear.category.admin.dto;

import com.rentwear.category.Category;
import com.rentwear.common.MediaUrls;

/** productCount tính cả sản phẩm HIDDEN. */
public record AdminCategoryDto(Long id, String name, String slug, String description, String iconUrl,
        Integer sortOrder, long productCount) {

    public static AdminCategoryDto of(Category c, long productCount, MediaUrls urls) {
        return new AdminCategoryDto(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                urls.toPublic(c.getIconUrl()),
                c.getSortOrder(), productCount);
    }
}
