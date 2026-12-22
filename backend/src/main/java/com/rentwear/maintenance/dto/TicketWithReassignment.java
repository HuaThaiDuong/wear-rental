package com.rentwear.maintenance.dto;

import com.rentwear.rental.ops.dto.ReassignReport;

/** Phiếu CLEANING không đổi đơn nào: hai danh sách của reassignment đều rỗng. */
public record TicketWithReassignment(MaintenanceRow ticket, ReassignReport reassignment) {
}
