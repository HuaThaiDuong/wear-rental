package com.rentwear.product.dto;

import java.util.List;

import com.rentwear.product.ProductMediaType;
import com.rentwear.rental.Variant;

/** GET /api/products/{slug} (contract iter2 5.1). variants []: tạm hết đồ. */
public record ProductDetailDto(Long id, String slug, String name, String description,
        Ref category, List<Ref> occasions, Long pricePerDay, Long depositAmount, Integer rentCount,
        List<Media> media, List<Variant> variants) {

    /** Danh mục hoặc dịp: đủ để hiện tên và link lọc. */
    public record Ref(Long id, String name, String slug) {
    }

    public record Media(ProductMediaType type, String url) {
    }
}
