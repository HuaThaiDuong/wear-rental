package com.rentwear.rental;

import com.rentwear.product.ProductSize;

/** Biến thể = (size, màu) của một sản phẩm; itemCount = số bộ cho thuê được. color null: sản phẩm một màu. */
public record Variant(ProductSize size, String color, int itemCount) {
}
