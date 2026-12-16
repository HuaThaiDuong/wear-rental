package com.rentwear.rental.cart.dto;

import java.util.List;

/** GET /api/me/cart. count = số dòng (số trên icon giỏ). */
public record CartDto(List<CartItemDto> items, int count) {
}
