package com.rentwear.rental.extension.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.rentwear.rental.extension.ExtensionStatus;
import com.rentwear.rental.extension.OrderExtension;

/** Một lần gia hạn của đơn (contract Iter4 4.2). expiresAt chỉ có khi đang chờ khách trả online. */
public record ExtensionDto(
        Long id,
        LocalDate oldEndDate,
        LocalDate newEndDate,
        int extraDays,
        Long fee,
        ExtensionStatus status,
        String failReason,
        Instant expiresAt,
        Instant createdAt,
        Instant appliedAt) {

    public static ExtensionDto from(OrderExtension e) {
        return new ExtensionDto(e.getId(), e.getOldEndDate(), e.getNewEndDate(),
                (int) ChronoUnit.DAYS.between(e.getOldEndDate(), e.getNewEndDate()), e.getFee(), e.getStatus(),
                e.getFailReason(), e.getStatus() == ExtensionStatus.PENDING ? e.getExpiresAt() : null,
                e.getCreatedAt(), e.getAppliedAt());
    }
}
