package com.rentwear.rental.staff.dto;

import java.time.Instant;

import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;

/** Một khoản thu/hoàn của đơn, nhân viên xem (contract 4). createdByName = tên nhân viên ghi nhận, PayOS là null. */
public record PaymentRowDto(
        Long id,
        PaymentType type,
        PaymentMethod method,
        Long amount,
        PaymentStatus status,
        String reference,
        String note,
        Instant paidAt,
        Instant createdAt,
        String createdByName) {

    public static PaymentRowDto from(Payment p) {
        return new PaymentRowDto(p.getId(), p.getType(), p.getMethod(), p.getAmount(), p.getStatus(),
                p.getReference(), p.getNote(), p.getPaidAt(), p.getCreatedAt(),
                p.getCreatedBy() == null ? null : p.getCreatedBy().getFullName());
    }
}
