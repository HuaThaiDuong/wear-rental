package com.rentwear.rental.staff.dto;

import java.time.Instant;

import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;

/**
 * Một khoản thu/hoàn của đơn, nhân viên xem (contract 4). createdByName = tên nhân viên ghi nhận, PayOS là null.
 * processedByName = người bấm "đã hoàn/đã thu", hoặc nhân viên quyết toán ngay tại quầy (contract Iter3 4.5).
 */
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
        String createdByName,
        PaymentPurpose purpose,
        String processedByName) {

    public static PaymentRowDto from(Payment p) {
        return new PaymentRowDto(p.getId(), p.getType(), p.getMethod(), p.getAmount(), p.getStatus(),
                p.getReference(), p.getNote(), p.getPaidAt(), p.getCreatedAt(),
                p.getCreatedBy() == null ? null : p.getCreatedBy().getFullName(), p.getPurpose(),
                p.getProcessedBy() == null ? null : p.getProcessedBy().getFullName());
    }
}
