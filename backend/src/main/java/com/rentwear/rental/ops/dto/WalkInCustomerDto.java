package com.rentwear.rental.ops.dto;

import com.rentwear.user.User;

/** Một dòng gợi ý của GET /api/staff/walk-in/customers. */
public record WalkInCustomerDto(Long userId, String fullName, String phone, String email) {

    public static WalkInCustomerDto from(User u) {
        return new WalkInCustomerDto(u.getId(), u.getFullName(), u.getPhone(), u.getEmail());
    }
}
