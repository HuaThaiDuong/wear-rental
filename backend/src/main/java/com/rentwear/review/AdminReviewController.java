package com.rentwear.review;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.review.dto.AdminReviewRow;
import com.rentwear.review.dto.ReviewVisibilityRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/reviews")
@RequiredArgsConstructor
public class AdminReviewController {
    private final ReviewService service;

    @GetMapping
    public PageResponse<AdminReviewRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) Boolean hidden,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, rating, hidden, page, limit);
    }

    @PatchMapping("/{id}/visibility")
    public AdminReviewRow setVisibility(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ReviewVisibilityRequest req) {
        return service.setVisibility(id, Long.valueOf(jwt.getSubject()), req);
    }
}
