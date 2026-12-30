package com.rentwear.account.dto;

import java.time.Instant;

import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserStatus;

/** AccountRow + address, lockedAt, updatedAt, orderCount (contract Iter3 6.1). */
public record AccountDetail(Long id, String email, String fullName, String phone, Role role, UserStatus status,
        String lockedReason, boolean mustChangePassword, Instant createdAt, String address, Instant lockedAt,
        Instant updatedAt, long orderCount) {

    public static AccountDetail from(User u, long orderCount) {
        return new AccountDetail(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getStatus(),
                u.getLockedReason(), u.isMustChangePassword(), u.getCreatedAt(), u.getAddress(), u.getLockedAt(),
                u.getUpdatedAt(), orderCount);
    }
}
