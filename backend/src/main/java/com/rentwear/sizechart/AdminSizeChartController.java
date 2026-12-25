package com.rentwear.sizechart;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.sizechart.dto.SizeChartDto;
import com.rentwear.sizechart.dto.SizeChartRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/categories/{id}/size-chart")
@RequiredArgsConstructor
public class AdminSizeChartController {
    private final SizeChartService service;

    @PutMapping
    public SizeChartDto replace(@PathVariable Long id, @Valid @RequestBody SizeChartRequest req) {
        return service.replace(id, req);
    }
}
