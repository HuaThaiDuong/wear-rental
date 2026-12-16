package com.rentwear.rental.order.dto;

import com.rentwear.rental.cart.dto.CartDto;

/** POST /api/me/orders/{id}/reorder: số dòng giỏ thêm được / bị bỏ qua, và giỏ sau khi thêm. */
public record ReorderResult(int added, int skipped, CartDto cart) {
}
