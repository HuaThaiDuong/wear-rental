package com.rentwear.payment;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.payment.dto.PaymentDto;
import com.rentwear.rental.order.dto.OrderDto;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** Trang thanh toán của khách (contract 8.1, 8.2). Chỉ CUSTOMER, do luật /api/me/orders/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/orders/{id}/payment")
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentService paymentService;

    @PostMapping
    public PaymentDto create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, HttpServletRequest request) {
        return paymentService.create(Long.valueOf(jwt.getSubject()), id,
                VnPaySigner.clientIp(request.getHeader("X-Forwarded-For"), request.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public OrderDto refresh(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return paymentService.refresh(Long.valueOf(jwt.getSubject()), id);
    }
}
