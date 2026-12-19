package com.rentwear.rental.staff.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.store.StoreDto;

/**
 * Chi tiết đơn cho nhân viên (contract 9.2): các field của OrderDto trừ cancellation, canPay;
 * thêm userId, customerEmail, bộ đồ thật của từng dòng, payments (xếp theo createdAt), canConfirmPayment, canCancel.
 */
public record StaffOrderDetail(
        Long id,
        String code,
        RentalOrderStatus status,
        OrderChannel channel,
        StoreDto store,
        LocalDate startDate,
        LocalDate endDate,
        Integer rentalDays,
        Long userId,
        String customerName,
        String customerPhone,
        String customerEmail,
        String note,
        Long rentalFee,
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
        List<Item> items,
        List<PaymentRowDto> payments,
        boolean canConfirmPayment,
        boolean canCancel) {

    /** OrderItemDto + bộ đồ thật đang giữ (itemId, itemCode, itemStatus) và active. */
    public record Item(
            Long id,
            Long productId,
            String productSlug,
            String productName,
            String thumbnailUrl,
            ProductSize size,
            String color,
            Long pricePerDay,
            Long depositAmount,
            Long rentalFee,
            Long itemId,
            String itemCode,
            ProductItemStatus itemStatus,
            boolean active) {
    }
}
