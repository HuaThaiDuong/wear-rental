package com.rentwear.rental.ops.dto;

/** POST /api/staff/orders/{id}/items/{lineId}/swap (contract Iter3 5.2). itemId null: tự chọn bộ thay thế. */
public record SwapRequest(Long itemId) {
}
