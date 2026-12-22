package com.rentwear.rental.event.dto;

import java.time.Instant;

import com.rentwear.rental.event.OrderEvent;
import com.rentwear.rental.event.OrderEventType;

/** Một dòng lịch sử đơn cho nhân viên (contract Iter3 4.4). actorName null: hệ thống, khách hoặc VNPay. */
public record OrderEventDto(Long id, OrderEventType type, String message, String actorName, Instant createdAt) {

    public static OrderEventDto from(OrderEvent e) {
        return new OrderEventDto(e.getId(), e.getType(), e.getMessage(),
                e.getActor() == null ? null : e.getActor().getFullName(), e.getCreatedAt());
    }
}
