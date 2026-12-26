package com.rentwear.rental.order;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.rental.order.dto.CancelRequest;
import com.rentwear.rental.order.dto.CheckoutRequest;
import com.rentwear.rental.order.dto.OrderDto;
import com.rentwear.rental.order.dto.OrderSummaryDto;
import com.rentwear.rental.order.dto.ReorderResult;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Đặt thuê và đơn của khách (contract 7). Chỉ CUSTOMER, do luật /api/me/orders trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/orders")
@RequiredArgsConstructor
public class MyOrderController {
    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest req) {
        // email tài khoản lấy từ token (claim "email" do TokenService ghi, email không đổi được)
        return orderService.checkout(userId(jwt), jwt.getClaimAsString("email"), req);
    }

    @GetMapping
    public PageResponse<OrderSummaryDto> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int limit) {
        return orderService.list(userId(jwt), status, page, limit);
    }

    @GetMapping("/{id}")
    public OrderDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.get(userId(jwt), id);
    }

    @PostMapping("/{id}/cancel")
    public OrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelRequest req) {
        return orderService.cancelMine(userId(jwt), id, req == null ? null : req.reason());
    }

    @PostMapping("/{id}/pay-on-pickup")
    public OrderDto payOnPickup(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.payOnPickup(userId(jwt), id);
    }

    @PostMapping("/{id}/reorder")
    public ReorderResult reorder(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.reorder(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
