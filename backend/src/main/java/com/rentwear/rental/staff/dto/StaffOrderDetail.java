package com.rentwear.rental.staff.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.ReturnCondition;
import com.rentwear.rental.event.dto.OrderEventDto;
import com.rentwear.rental.extension.dto.ExtensionDto;
import com.rentwear.rental.ops.dto.SettlementDto;
import com.rentwear.store.StoreDto;

/**
 * Chi tiết đơn cho nhân viên (contract 9.2): các field của OrderDto trừ cancellation, canPay;
 * thêm userId, customerEmail, bộ đồ thật của từng dòng, payments (xếp theo createdAt), canConfirmPayment, canCancel.
 * Iter3 (4.2): người tạo/giao, canPickup, canReturn, events (cũ trước), settlement (null khi chưa quyết toán).
 * Iter4 (4.1): canExtend (chưa xét vướng lịch), extensions (cũ trước).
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
        String createdByName,
        String pickedUpByName,
        List<Item> items,
        List<PaymentRowDto> payments,
        boolean canConfirmPayment,
        boolean canCancel,
        boolean canPickup,
        boolean paymentRequiredAtPickup,
        boolean canReturn,
        List<OrderEventDto> events,
        SettlementDto settlement,
        boolean canExtend,
        List<ExtensionDto> extensions) {

    /** OrderItemDto + bộ đồ thật đang giữ (itemId, itemCode, itemStatus), active; itemReady = bộ đang AVAILABLE. */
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
            Instant returnedAt,
            ReturnCondition returnCondition,
            Integer lateDays,
            Long lateFee,
            Long damageFee,
            String inspectionNote,
            Long itemId,
            String itemCode,
            ProductItemStatus itemStatus,
            boolean active,
            boolean canSwap,
            boolean itemReady) {
    }
}
