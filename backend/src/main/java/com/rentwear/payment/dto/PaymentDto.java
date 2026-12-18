package com.rentwear.payment.dto;

import java.time.Instant;

import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentStatus;

/** Trang thanh toán (contract 4, v1.3). sandbox = true khi VNPAY_PAY_URL chứa "sandbox". */
public record PaymentDto(
        PaymentMethod provider,
        PaymentStatus status,
        Long amount,
        String checkoutUrl,
        String description,
        Instant expiresAt,
        boolean sandbox) {
}
