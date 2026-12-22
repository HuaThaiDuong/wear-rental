package com.rentwear.maintenance.dto;

import java.util.List;

import com.rentwear.common.PageResponse;

/** PageResponse thêm counts: mọi phiếu đang mở, không theo bộ lọc. */
public record MaintenancePage(List<MaintenanceRow> items, int page, int limit, long totalItems, int totalPages,
        Counts counts) {

    public record Counts(long cleaningOpen, long repairOpen, long overdue) {
    }

    public static MaintenancePage of(PageResponse<MaintenanceRow> p, Counts counts) {
        return new MaintenancePage(p.items(), p.page(), p.limit(), p.totalItems(), p.totalPages(), counts);
    }
}
