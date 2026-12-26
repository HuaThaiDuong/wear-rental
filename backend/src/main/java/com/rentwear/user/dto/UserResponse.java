package com.rentwear.user.dto;

import java.time.Instant;

import com.rentwear.user.Role;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        String address,
        Role role,
        MeasurementsDto measurements,
        Instant createdAt,
        boolean mustChangePassword) {
}
