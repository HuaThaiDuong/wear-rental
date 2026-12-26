package com.rentwear.fitting;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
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
import com.rentwear.fitting.dto.CreateFittingRequest;
import com.rentwear.fitting.dto.FittingDto;
import com.rentwear.fitting.dto.SlotsDto;
import com.rentwear.rental.order.dto.CancelRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Chỉ CUSTOMER, do luật /api/me/fittings/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/fittings")
@RequiredArgsConstructor
public class FittingController {
    private final FittingService service;

    @GetMapping("/slots")
    public SlotsDto slots(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return service.slots(date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FittingDto book(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateFittingRequest req) {
        return service.book(userId(jwt), req);
    }

    @GetMapping
    public PageResponse<FittingDto> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int limit) {
        return service.mine(userId(jwt), page, limit);
    }

    @PostMapping("/{id}/cancel")
    public FittingDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelRequest req) {
        return service.cancelMine(userId(jwt), id, req == null ? null : req.reason());
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
