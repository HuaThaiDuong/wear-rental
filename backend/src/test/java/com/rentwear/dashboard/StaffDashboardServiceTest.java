package com.rentwear.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.job.JobRunner;
import com.rentwear.maintenance.MaintenanceService;
import com.rentwear.maintenance.dto.MaintenancePage;
import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.ops.ReturnFees;

// Điều kiện lọc và thứ tự của từng danh sách chạy trên Postgres ở state/h9/skills/check.sh
class StaffDashboardServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");

    private final RentalOrderRepository orders = mock();
    private final MaintenanceService maintenance = mock();
    private final RentalPolicies policies = mock();
    private final JobRunner jobRunner = mock();
    private final StaffDashboardService service = new StaffDashboardService(orders, maintenance, policies,
            new ReturnFees(policies), jobRunner, mock(OrderExpiryService.class),
            new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, TimeConfig.VIETNAM));

    private static RentalOrderItem line(long price, Instant returnedAt) {
        RentalOrderItem i = new RentalOrderItem();
        i.setPricePerDay(price);
        i.setEndDate(TODAY.minusDays(3));
        i.setReturnedAt(returnedAt);
        return i;
    }

    private static MaintenanceRow ticket(long id, LocalDate due) {
        return new MaintenanceRow(id, null, null, null, null, null, null, null, null, null, null, null, due, null,
                false, null, null, null, null, null, null);
    }

    @Test
    void overdueFeeOnlyForItemsStillOut_countsAndDueTickets() {
        RentalOrder late = new RentalOrder();
        late.setId(7L);
        late.setStatus(RentalOrderStatus.PICKED_UP);
        late.setEndDate(TODAY.minusDays(3));
        late.setItems(List.of(line(180_000, null), line(99_000, null), line(500_000, NOW)));
        Page<RentalOrder> none = Page.empty();
        // Thứ tự gọi: nhận hôm nay, trả hôm nay, quá hạn, sắp trả
        given(orders.findAll(any(Specification.class), any(Pageable.class))).willReturn(none, none,
                new PageImpl<>(List.of(late), PageRequest.of(0, 20), 25), none);
        given(orders.count(any(Specification.class))).willReturn(1L, 2L);
        given(policies.lateFeePercentPerDay()).willReturn(50);
        given(maintenance.list(null, null, null, false, 1, 20)).willReturn(new MaintenancePage(
                Stream.of(TODAY.minusDays(1), TODAY.plusDays(2), TODAY.plusDays(3), null)
                        .map(d -> ticket(d == null ? 0 : d.getDayOfMonth(), d)).toList(),
                1, 20, 8, 1, new MaintenancePage.Counts(6, 2, 1)));

        var d = service.get();

        assertThat(d.overdue()).singleElement().satisfies(r -> {
            assertThat(r.order().lateDays()).isEqualTo(3);
            // 180.000 × 50% × 3 = 270.000; 99.000 × 50% × 3 = 148.500 → 148.000; bộ đã trả không tính
            assertThat(r.estimatedLateFee()).isEqualTo(418_000);
        });
        assertThat(d.counts()).hasToString("Counts[pickupsToday=0, returnsToday=0, overdue=25, dueSoon=0, "
                + "pendingPayment=1, codUnpaid=2, cleaningOpen=6, repairOpen=2, maintenanceOverdue=1]");
        assertThat(d.maintenanceDue()).extracting(MaintenanceRow::id).containsExactly(21L, 24L);
        var steps = inOrder(jobRunner, maintenance);
        steps.verify(jobRunner).runIfStale();
        steps.verify(maintenance).list(null, null, null, false, 1, 20);
    }
}
