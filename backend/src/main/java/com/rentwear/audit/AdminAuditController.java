package com.rentwear.audit;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.audit.dto.AuditLogRow;
import com.rentwear.common.PageResponse;

import lombok.RequiredArgsConstructor;

/** Chỉ xem. Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
public class AdminAuditController {
    private final AuditQueryService service;

    @GetMapping
    public PageResponse<AuditLogRow> list(
            @RequestParam(required = false) List<AuditAction> action,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "30") int limit) {
        return service.list(action, q, from, to, page, limit);
    }
}
