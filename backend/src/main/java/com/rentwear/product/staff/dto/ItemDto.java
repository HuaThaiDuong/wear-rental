package com.rentwear.product.staff.dto;

import java.time.Instant;

import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

public record ItemDto(Long id, String code, ProductSize size, String color, ProductItemStatus status,
        Instant createdAt) {

    public static ItemDto from(ProductItem i) {
        return new ItemDto(i.getId(), i.getCode(), i.getSize(), i.getColor(), i.getStatus(), i.getCreatedAt());
    }
}
