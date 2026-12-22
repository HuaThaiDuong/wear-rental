package com.rentwear.timeline.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rentwear.maintenance.MaintenanceStatus;
import com.rentwear.maintenance.MaintenanceType;
import com.rentwear.rental.RentalOrderStatus;

/**
 * Một thanh trên lịch (contract Iter3 6.6). kind ORDER chỉ có các field order..., customerName; kind MAINTENANCE chỉ có
 * ticketId, type, status.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TimelineSegment(Kind kind, Long orderId, String orderCode, RentalOrderStatus orderStatus,
        String customerName, Long ticketId, MaintenanceType type, MaintenanceStatus status, LocalDate start,
        LocalDate end, boolean overdue, boolean clippedStart, boolean clippedEnd) {

    public enum Kind {
        ORDER,
        MAINTENANCE
    }
}
