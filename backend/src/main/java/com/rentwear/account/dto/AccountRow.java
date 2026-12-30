package com.rentwear.account.dto;

import java.time.Instant;

import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserStatus;

public record AccountRow(Long id, String email, String fullName, String phone, Role role, UserStatus status,
        String lockedReason, boolean mustChangePassword, Instant createdAt) {

    public static AccountRow from(User u) {
        return new AccountRow(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus(),
                u.getLockedReason(), u.isMustChangePassword(), u.getCreatedAt());
    }
}
