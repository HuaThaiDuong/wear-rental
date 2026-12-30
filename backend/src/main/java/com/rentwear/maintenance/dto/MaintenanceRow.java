package com.rentwear.maintenance.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.maintenance.MaintenanceStatus;
import com.rentwear.maintenance.MaintenanceTicket;
import com.rentwear.maintenance.MaintenanceType;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.OrderCodes;
import com.rentwear.user.User;

/** Một phiếu bảo trì (contract Iter3 6.5). */
public record MaintenanceRow(Long id, MaintenanceType type, MaintenanceStatus status, Long itemId, String itemCode,
        Long productId, String productName, String thumbnailUrl, ProductSize size, String color, String note,
        Long cost, LocalDate dueDate, String dueOrderCode, boolean overdue, String sourceOrderCode, Instant createdAt,
        Instant startedAt, Instant completedAt, String createdByName, String completedByName) {

    /** Gọi trong transaction: các quan hệ của phiếu kiểu LAZY. */
    public static MaintenanceRow from(MaintenanceTicket t, String thumbnailUrl, String dueOrderCode, LocalDate today) {
        ProductItem i = t.getProductItem();
        return new MaintenanceRow(t.getId(), t.getType(), t.getStatus(), i.getId(), i.getCode(),
                i.getProduct().getId(), i.getProduct().getName(), thumbnailUrl, i.getSize(), i.getColor(),
                t.getNote(), t.getCost(), t.getDueDate(), dueOrderCode, isOverdue(t, today),
                t.getSourceOrderItem() == null ? null
                        : OrderCodes.format(t.getSourceOrderItem().getOrder().getId()),
                t.getCreatedAt(), t.getStartedAt(), t.getCompletedAt(), name(t.getCreatedBy()),
                name(t.getCompletedBy()));
    }

    /** Phiếu đang mở mà đã tới hạn. */
    public static boolean isOverdue(MaintenanceTicket t, LocalDate today) {
        return (t.getStatus() == MaintenanceStatus.OPEN || t.getStatus() == MaintenanceStatus.IN_PROGRESS)
                && t.getDueDate() != null && !t.getDueDate().isAfter(today);
    }

    private static String name(User u) {
        return u == null ? null : u.getFullName();
    }
}
