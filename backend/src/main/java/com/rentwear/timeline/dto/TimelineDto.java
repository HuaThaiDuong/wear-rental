package com.rentwear.timeline.dto;

import java.time.LocalDate;
import java.util.List;

/** GET /api/staff/timeline: phân trang theo bộ đồ. */
public record TimelineDto(LocalDate from, LocalDate to, LocalDate today, List<TimelineItem> items, int page,
        int limit, long totalItems, int totalPages) {
}
