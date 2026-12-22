package com.rentwear.maintenance;

import java.util.List;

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

import com.rentwear.maintenance.dto.CompleteTicketRequest;
import com.rentwear.maintenance.dto.CreateTicketRequest;
import com.rentwear.maintenance.dto.MaintenancePage;
import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.maintenance.dto.RetireTicketRequest;
import com.rentwear.maintenance.dto.TicketWithReassignment;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/maintenance")
@RequiredArgsConstructor
public class MaintenanceController {
    private final MaintenanceService service;

    @GetMapping
    public MaintenancePage list(
            @RequestParam(required = false) MaintenanceType type,
            @RequestParam(required = false) List<MaintenanceStatus> status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean overdue,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(type, status, q, overdue, page, limit);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketWithReassignment create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateTicketRequest req) {
        return service.create(req, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/start")
    public MaintenanceRow start(@PathVariable Long id) {
        return service.start(id);
    }

    @PostMapping("/{id}/complete")
    public MaintenanceRow complete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody CompleteTicketRequest req) {
        return service.complete(id, req, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/retire")
    public TicketWithReassignment retire(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody RetireTicketRequest req) {
        return service.retire(id, req.note(), Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/cancel")
    public MaintenanceRow cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.cancel(id, Long.valueOf(jwt.getSubject()));
    }
}
