package com.rentwear.rental.staff;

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

import com.rentwear.common.PageResponse;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.StaffCancelRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.rental.staff.dto.StaffOrderRow;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Đơn thuê cho nhân viên (contract 9). Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/orders")
@RequiredArgsConstructor
public class StaffOrderController {
    private final StaffOrderService service;

    @GetMapping
    public PageResponse<StaffOrderRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, status, from, to, sort, page, limit);
    }

    @GetMapping("/{id}")
    public StaffOrderDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/confirm-payment")
    public StaffOrderDetail confirmPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ConfirmPaymentRequest req) {
        return service.confirmPayment(id, Long.valueOf(jwt.getSubject()), req);
    }

    @PostMapping("/{id}/cancel")
    public StaffOrderDetail cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody StaffCancelRequest req) {
        return service.cancel(id, Long.valueOf(jwt.getSubject()), req.reason());
    }
}
