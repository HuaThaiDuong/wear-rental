package com.rentwear.rental.staff.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.ops.ReturnFees;

/** Một dòng trong danh sách đơn của nhân viên (contract 9.1). overdue, lateDays tính theo today truyền vào from. */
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
        Instant createdAt,
        boolean overdue,
        int lateDays) {

    /** Gọi trong transaction (đếm items kiểu LAZY). */
    public static StaffOrderRow from(RentalOrder o, LocalDate today) {
        int lateDays = ReturnFees.lateDays(o, today);
        return new StaffOrderRow(o.getId(), OrderCodes.format(o.getId()), o.getStatus(), o.getChannel(),
                o.getCustomerName(), o.getCustomerPhone(), o.getStartDate(), o.getEndDate(), o.getItems().size(),
                o.getTotalAmount(), o.isPayOnPickup(), o.getPaidAt(), o.getHoldExpiresAt(), o.getCreatedAt(),
                lateDays > 0, lateDays);
    }
}
