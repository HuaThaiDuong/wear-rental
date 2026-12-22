package com.rentwear.customer.dto;

import java.time.Instant;

import com.rentwear.customer.CustomerRisk;
import com.rentwear.user.UserStatus;

/** Một dòng danh sách khách (contract Iter3 6.2). */
public record CustomerRow(Long id, String fullName, String email, String phone, UserStatus status, Instant createdAt,
        long orderCount, long activeCount, long totalSpent, Instant lastOrderAt, CustomerRisk risk,
        CustomerFlags flags) {
}
