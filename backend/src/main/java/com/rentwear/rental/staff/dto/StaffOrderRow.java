package com.rentwear.rental.staff.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;

/** Một dòng trong danh sách đơn của nhân viên (contract 9.1). */
public record StaffOrderRow(
        Long id,
        String code,
        RentalOrderStatus status,
        OrderChannel channel,
        String customerName,
        String customerPhone,
        LocalDate startDate,
        LocalDate endDate,
        int itemCount,
        Long totalAmount,
        boolean payOnPickup,
        Instant paidAt,
        Instant holdExpiresAt,
        Instant createdAt) {
}
