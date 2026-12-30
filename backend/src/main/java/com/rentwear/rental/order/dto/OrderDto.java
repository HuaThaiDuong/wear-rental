package com.rentwear.rental.order.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.extension.dto.ExtensionDto;
import com.rentwear.store.StoreDto;

/**
 * Khách xem đơn của mình (contract 4). items xếp theo productName, size, id. overdue, lateDays tính lúc gọi API;
 * lateFee → extraCharge là số quyết toán đã lưu (contract Iter3 4.1). canExtend chưa xét vướng lịch, extensions cũ trước
 * (Iter4 4.1). Không có tên nhân viên, lịch sử đơn, mã tem.
 */
public record OrderDto(
        Long id,
        String code,
        RentalOrderStatus status,
        OrderChannel channel,
        StoreDto store,
        LocalDate startDate,
        LocalDate endDate,
        Integer rentalDays,
        String customerName,
        String customerPhone,
        String note,
        Long rentalFee,
        String voucherCode,
        Long discountAmount,
        Long depositAmount,
        Long totalAmount,
        Instant holdExpiresAt,
        boolean payOnPickup,
        Instant paidAt,
        Instant createdAt,
        Instant cancelledAt,
        CancelledBy cancelledBy,
        String cancelReason,
        Long cancelFee,
        Long refundAmount,
        Instant pickedUpAt,
        Instant returnedAt,
        Instant completedAt,
        boolean overdue,
        int lateDays,
        Long lateFee,
        Long damageFee,
        Long depositRefund,
        Long extraCharge,
        List<OrderItemDto> items,
        boolean canPay,
        CancellationDto cancellation,
        boolean canExtend,
        List<ExtensionDto> extensions) {
}
