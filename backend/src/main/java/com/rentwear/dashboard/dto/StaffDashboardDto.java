package com.rentwear.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.rental.staff.dto.StaffOrderRow;

/** GET /api/staff/dashboard (contract Iter3 6.7). Mỗi danh sách tối đa 20 dòng, counts đếm đủ. */
public record StaffDashboardDto(LocalDate today, Counts counts, List<StaffOrderRow> pickupsToday,
        List<StaffOrderRow> returnsToday, List<OverdueOrderRow> overdue, List<StaffOrderRow> dueSoon,
        List<MaintenanceRow> maintenanceDue) {

    public record Counts(long pickupsToday, long returnsToday, long overdue, long dueSoon, long pendingPayment,
            long codUnpaid, long cleaningOpen, long repairOpen, long maintenanceOverdue) {
    }
}
