package com.rentwear.messaging.dto;

import com.rentwear.product.Product;
import com.rentwear.product.ProductStatus;

/** Thẻ sản phẩm trong tin. available: sản phẩm còn hiện trên web, frontend mới cho bấm vào. */
public record ChatProductResponse(
        Long id,
        String slug,
        String name,
        String thumbnailUrl,
        Long pricePerDay,
        boolean available) {

    public static ChatProductResponse of(Product p, String thumbnailUrl) {
        return new ChatProductResponse(p.getId(), p.getSlug(), p.getName(), thumbnailUrl, p.getPricePerDay(),
                p.getStatus() == ProductStatus.ACTIVE);
    }
}
