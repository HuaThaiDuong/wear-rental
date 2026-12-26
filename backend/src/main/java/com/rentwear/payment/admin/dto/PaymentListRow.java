package com.rentwear.payment.admin.dto;

import java.time.Instant;

import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.OrderCodes;

/** Một dòng Payment List (contract Iter3 6.3). */
public record PaymentListRow(Long id, Long orderId, String orderCode, String customerName, PaymentType type,
        PaymentPurpose purpose, PaymentMethod method, Long amount, PaymentStatus status, String reference,
        String note, Instant createdAt, Instant paidAt, String createdByName, String processedByName) {

    /** Gọi trong transaction: order, createdBy, processedBy kiểu LAZY. */
    public static PaymentListRow from(Payment p) {
        return new PaymentListRow(p.getId(), p.getOrder().getId(), OrderCodes.format(p.getOrder().getId()),
                p.getOrder().getCustomerName(), p.getType(), p.getPurpose(), p.getMethod(), p.getAmount(),
                p.getStatus(), p.getReference(), p.getNote(), p.getCreatedAt(), p.getPaidAt(),
                p.getCreatedBy() == null ? null : p.getCreatedBy().getFullName(),
                p.getProcessedBy() == null ? null : p.getProcessedBy().getFullName());
    }
}
