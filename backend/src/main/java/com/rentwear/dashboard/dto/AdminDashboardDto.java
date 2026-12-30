package com.rentwear.dashboard.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.rentwear.job.dto.JobStatusDto;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;

/** GET /api/admin/dashboard (contract Iter3 6.8). previousRevenueTotal: khoảng liền trước, cùng số ngày. */
public record AdminDashboardDto(LocalDate from, LocalDate to, RevenueDto revenue, long previousRevenueTotal,
        List<CashFlowDay> cashFlow, Map<RentalOrderStatus, Long> ordersByStatus,
        Map<OrderChannel, Long> ordersByChannel, List<TopProduct> topProducts, UtilizationDto utilization,
        double noShowRate, double avgRentalDays, long newCustomers, List<JobStatusDto> jobs) {
}
