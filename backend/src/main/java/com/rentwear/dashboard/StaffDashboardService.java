package com.rentwear.dashboard;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.dashboard.dto.OverdueOrderRow;
import com.rentwear.dashboard.dto.StaffDashboardDto;
import com.rentwear.job.JobRunner;
import com.rentwear.maintenance.MaintenanceService;
import com.rentwear.maintenance.dto.MaintenancePage;
import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.ops.ReturnFees;
import com.rentwear.rental.staff.dto.StaffOrderRow;

import lombok.RequiredArgsConstructor;

/** Việc trong ngày của nhân viên (contract Iter3 6.7). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class StaffDashboardService {
    static final int MAX_ROWS = 20;
    static final int MAINTENANCE_DUE_DAYS = 2;

    private final RentalOrderRepository orderRepository;
    private final MaintenanceService maintenance;
    private final RentalPolicies policies;
    private final ReturnFees fees;
    private final JobRunner jobRunner;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    public StaffDashboardDto get() {
        jobRunner.runIfStale();
        expiry.expireOverdue();
        LocalDate today = LocalDate.now(clock);
        // Danh sách này xếp hạn gần nhất trước, phiếu không có hạn ở cuối: 20 dòng đầu đủ để lọc phiếu sắp tới hạn
        MaintenancePage tickets = maintenance.list(null, null, null, false, 1, MAX_ROWS);
        List<MaintenanceRow> maintenanceDue = tickets.items().stream()
                .filter(t -> t.dueDate() != null && !t.dueDate().isAfter(today.plusDays(MAINTENANCE_DUE_DAYS)))
                .toList();
        return tx.execute(s -> {
            Page<RentalOrder> pickups = find(is(RentalOrderStatus.CONFIRMED)
                    .and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("startDate"), today))
                    .and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("endDate"), today)), "startDate");
            Page<RentalOrder> returns = find(is(RentalOrderStatus.PICKED_UP)
                    .and((r, q, cb) -> cb.equal(r.get("endDate"), today)), "endDate");
            Page<RentalOrder> overdue = find(is(RentalOrderStatus.PICKED_UP)
                    .and((r, q, cb) -> cb.lessThan(r.get("endDate"), today)), "endDate");
            Page<RentalOrder> dueSoon = find(is(RentalOrderStatus.PICKED_UP)
                    .and((r, q, cb) -> cb.greaterThan(r.get("endDate"), today))
                    .and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("endDate"),
                            today.plusDays(policies.returnReminderDays()))), "endDate");
            long pendingPayment = orderRepository.count(is(RentalOrderStatus.PENDING_PAYMENT));
            // Như RentalOrder.isAwaitingPickupPayment
            long codUnpaid = orderRepository.count(is(RentalOrderStatus.CONFIRMED)
                    .and((r, q, cb) -> cb.and(cb.isTrue(r.get("payOnPickup")), cb.isNull(r.get("paidAt")))));
            return new StaffDashboardDto(today,
                    new StaffDashboardDto.Counts(pickups.getTotalElements(), returns.getTotalElements(),
                            overdue.getTotalElements(), dueSoon.getTotalElements(), pendingPayment, codUnpaid,
                            tickets.counts().cleaningOpen(), tickets.counts().repairOpen(),
                            tickets.counts().overdue()),
                    rows(pickups, today), rows(returns, today),
                    overdue.map(o -> new OverdueOrderRow(StaffOrderRow.from(o, today), lateFee(o, today)))
                            .getContent(),
                    rows(dueSoon, today), maintenanceDue);
        });
    }

    /** Phí trễ của các bộ khách còn giữ, cùng công thức với trả đồ. Bộ đã trả trước đó đã chốt phí riêng. */
    private long lateFee(RentalOrder order, LocalDate today) {
        return order.getItems().stream().filter(i -> i.getReturnedAt() == null)
                .mapToLong(i -> fees.lateFee(i.getPricePerDay(), ReturnFees.lateDays(i.getEndDate(), today)))
                .sum();
    }

    private Page<RentalOrder> find(Specification<RentalOrder> spec, String sort) {
        return orderRepository.findAll(spec, PageRequest.of(0, MAX_ROWS, Sort.by(sort, "id")));
    }

    private static List<StaffOrderRow> rows(Page<RentalOrder> orders, LocalDate today) {
        return orders.map(o -> StaffOrderRow.from(o, today)).getContent();
    }

    private static Specification<RentalOrder> is(RentalOrderStatus status) {
        return (r, q, cb) -> cb.equal(r.get("status"), status);
    }
}
