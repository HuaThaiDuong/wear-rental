package com.rentwear.timeline;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.timeline.dto.TimelineDto;

import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/timeline")
@RequiredArgsConstructor
public class TimelineController {
    private final TimelineService service;

    /** from trống: hôm nay. */
    @GetMapping
    public TimelineDto get(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(defaultValue = "14") int days,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) ProductSize size,
            @RequestParam(required = false) List<ProductItemStatus> status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "30") int limit) {
        return service.get(from, days, q, productId, size, status, page, limit);
    }
}
