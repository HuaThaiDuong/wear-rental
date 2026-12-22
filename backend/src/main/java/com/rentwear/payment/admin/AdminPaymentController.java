package com.rentwear.payment.admin;

import java.time.LocalDate;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.payment.admin.dto.PaymentListRow;
import com.rentwear.payment.admin.dto.PaymentPage;
import com.rentwear.payment.admin.dto.ProcessPaymentRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/payments")
@RequiredArgsConstructor
public class AdminPaymentController {
    private final AdminPaymentService service;

    @GetMapping
    public PaymentPage list(
            @RequestParam(required = false) PaymentType type,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) PaymentPurpose purpose,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(type, method, status, purpose, from, to, q, page, limit);
    }

    @PostMapping("/{id}/process")
    public PaymentListRow process(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ProcessPaymentRequest req) {
        return service.process(id, Long.valueOf(jwt.getSubject()), req);
    }
}
