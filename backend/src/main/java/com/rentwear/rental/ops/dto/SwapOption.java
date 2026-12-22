package com.rentwear.rental.ops.dto;

import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;

/** Một bộ có thể đổi sang (contract Iter3 5.2). */
public record SwapOption(Long itemId, String code, ProductItemStatus status) {

    public static SwapOption from(ProductItem i) {
        return new SwapOption(i.getId(), i.getCode(), i.getStatus());
    }
}
