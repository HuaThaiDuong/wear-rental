package com.rentwear.review;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.review.dto.CreateReviewRequest;
import com.rentwear.review.dto.OrderReviewLine;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Chỉ CUSTOMER, do luật /api/me/orders/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/orders/{id}/reviews")
@RequiredArgsConstructor
public class OrderReviewController {
    private final ReviewService service;

    @GetMapping
    public List<OrderReviewLine> list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.ofOrder(Long.valueOf(jwt.getSubject()), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderReviewLine create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody CreateReviewRequest req) {
        return service.create(Long.valueOf(jwt.getSubject()), id, req);
    }
}
