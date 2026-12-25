package com.rentwear.fitting;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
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
import com.rentwear.fitting.dto.StaffFittingDto;
import com.rentwear.rental.staff.dto.StaffCancelRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** STAFF, ADMIN, do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/fittings")
@RequiredArgsConstructor
public class StaffFittingController {
    private final FittingService service;

    @GetMapping
    public PageResponse<StaffFittingDto> list(
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
            @RequestParam(required = false) FittingStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int limit) {
        return service.list(from, to, status, q, page, limit);
    }

    @PostMapping("/{id}/done")
    public StaffFittingDto done(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.finish(id, Long.valueOf(jwt.getSubject()), FittingStatus.DONE);
    }

    @PostMapping("/{id}/no-show")
    public StaffFittingDto noShow(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.finish(id, Long.valueOf(jwt.getSubject()), FittingStatus.NO_SHOW);
    }

    @PostMapping("/{id}/cancel")
    public StaffFittingDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody StaffCancelRequest req) {
        return service.cancelByStaff(id, Long.valueOf(jwt.getSubject()), req.reason());
    }
}
