package com.rentwear.rental.order.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.rental.RentalOrderStatus;

/**
 * Một dòng trong "Đơn thuê của tôi" (contract 4). firstItem = món đầu theo thứ tự items của OrderDto.
 * paidAt đi kèm payOnPickup để biết đơn trả khi nhận đồ đã thu tiền chưa.
 */
public record OrderSummaryDto(
        Long id,
        String code,
        RentalOrderStatus status,
        LocalDate startDate,
        LocalDate endDate,
        Integer rentalDays,
        Long totalAmount,
        int itemCount,
        FirstItem firstItem,
        Instant holdExpiresAt,
        boolean payOnPickup,
        Instant paidAt,
        Instant createdAt) {

    public record FirstItem(String productName, String thumbnailUrl) {
    }
}
