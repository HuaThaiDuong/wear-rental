package com.rentwear.dashboard;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.dashboard.dto.AdminDashboardDto;

import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {
    private final AdminDashboardService service;

    /** to trống: hôm nay; from trống: 30 ngày tính tới to. */
    @GetMapping
    public AdminDashboardDto get(@RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return service.get(from, to);
    }
}
