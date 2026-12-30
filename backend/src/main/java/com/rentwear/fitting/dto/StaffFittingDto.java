package com.rentwear.fitting.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.rentwear.fitting.FittingStatus;
import com.rentwear.rental.CancelledBy;

/** FittingDto cho nhân viên. canCancel: nhân viên còn hủy được; canFinish: bấm "đã thử", "không tới" được. */
public record StaffFittingDto(Long id, LocalDate date, int hour, String timeLabel, FittingStatus status,
        String customerName, String customerPhone, String note, FittingDto.FittingStore store,
        List<FittingDto.Item> items, boolean canCancel, CancelledBy cancelledBy, String cancelReason,
        Instant createdAt, Long userId, String customerEmail, boolean canFinish, String handledByName) {

    public static StaffFittingDto of(FittingDto f, Long userId, String customerEmail, boolean canFinish,
            String handledByName) {
        return new StaffFittingDto(f.id(), f.date(), f.hour(), f.timeLabel(), f.status(), f.customerName(),
                f.customerPhone(), f.note(), f.store(), f.items(), f.status() == FittingStatus.BOOKED,
                f.cancelledBy(), f.cancelReason(), f.createdAt(), userId, customerEmail, canFinish, handledByName);
    }
}
