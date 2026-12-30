package com.rentwear.timeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.maintenance.MaintenanceTicket;
import com.rentwear.maintenance.MaintenanceType;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.timeline.dto.TimelineSegment;

// Truy vấn và phân trang chạy trên Postgres ở ListQueriesIntegrationTest
class TimelineServiceTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");
    private static final LocalDate TO = TODAY.plusDays(13);

    private static LocalDate day(int offset) {
        return TODAY.plusDays(offset);
    }

    private static RentalOrderItem booking(RentalOrderStatus status, int start, int end) {
        RentalOrder o = new RentalOrder();
        o.setId(123L);
        o.setStatus(status);
        o.setEndDate(day(end));
        RentalOrderItem r = new RentalOrderItem();
        r.setOrder(o);
        r.setStartDate(day(start));
        r.setEndDate(day(end));
        return r;
    }

    private static MaintenanceTicket ticket(int created, Integer due) {
        MaintenanceTicket t = new MaintenanceTicket();
        t.setId(9L);
        t.setType(MaintenanceType.CLEANING);
        // 0h30 giờ VN: tính theo UTC sẽ lệch về hôm trước
        t.setCreatedAt(day(created).atTime(0, 30).atZone(TimeConfig.VIETNAM).toInstant());
        t.setDueDate(due == null ? null : day(due));
        return t;
    }

    /** "start..end" theo số ngày từ hôm nay, thêm dấu < > khi bị cắt, ! khi quá hạn. */
    private static String show(TimelineSegment s) {
        return (s.clippedStart() ? "<" : "") + TODAY.until(s.start()).getDays() + ".." + TODAY.until(s.end()).getDays()
                + (s.clippedEnd() ? ">" : "") + (s.overdue() ? "!" : "");
    }

    private static List<String> orders(RentalOrderItem r, LocalDate from, LocalDate to) {
        return TimelineService.segments(List.of(r), List.of(), from, to, TODAY).stream()
                .map(TimelineServiceTest::show).toList();
    }

    private static List<String> tickets(MaintenanceTicket t, LocalDate from, LocalDate to) {
        return TimelineService.segments(List.of(), List.of(t), from, to, TODAY).stream()
                .map(TimelineServiceTest::show).toList();
    }

    @Test
    void order_clippedToRange() {
        assertThat(orders(booking(RentalOrderStatus.CONFIRMED, 2, 4), TODAY, TO)).containsExactly("2..4");
        assertThat(orders(booking(RentalOrderStatus.PICKED_UP, -2, 1), TODAY, TO)).containsExactly("<0..1");
        assertThat(orders(booking(RentalOrderStatus.CONFIRMED, 13, 15), TODAY, TO)).containsExactly("13..13>");
        assertThat(orders(booking(RentalOrderStatus.CONFIRMED, -1, 14), TODAY, TO)).containsExactly("<0..13>");
        assertThat(orders(booking(RentalOrderStatus.CONFIRMED, 14, 15), TODAY, TO)).isEmpty();
    }

    @Test
    void pickedUpOverdue_stretchesToToday() {
        assertThat(orders(booking(RentalOrderStatus.PICKED_UP, -5, -2), TODAY, TO)).containsExactly("<0..0!");
        assertThat(orders(booking(RentalOrderStatus.PICKED_UP, -5, -2), day(-7), day(-1))).containsExactly("-5..-1>!");
        assertThat(orders(booking(RentalOrderStatus.PICKED_UP, -5, -2), day(1), TO)).isEmpty();
        assertThat(orders(booking(RentalOrderStatus.PICKED_UP, -5, 0), TODAY, TO)).containsExactly("<0..0");
        // Chưa giao thì không kéo
        assertThat(orders(booking(RentalOrderStatus.CONFIRMED, -5, -2), TODAY, TO)).isEmpty();
    }

    @Test
    void maintenance_toDayBeforeDue_orToday() {
        assertThat(tickets(ticket(-1, null), day(-3), TO)).containsExactly("-1..0");
        assertThat(tickets(ticket(0, 4), TODAY, TO)).containsExactly("0..3");
        assertThat(tickets(ticket(-4, 0), TODAY, TO)).containsExactly("<0..0!");
        assertThat(tickets(ticket(0, null), day(1), TO)).isEmpty();
    }

    @Test
    void sortedByStart_eachKindHasOwnFields() {
        var s = TimelineService.segments(List.of(booking(RentalOrderStatus.CONFIRMED, 3, 4)), List.of(ticket(0, 3)),
                TODAY, TO, TODAY);
        assertThat(s).extracting(TimelineSegment::kind)
                .containsExactly(TimelineSegment.Kind.MAINTENANCE, TimelineSegment.Kind.ORDER);
        assertThat(s.get(0).ticketId()).isEqualTo(9L);
        assertThat(s.get(0).orderId()).isNull();
        assertThat(s.get(1).orderCode()).isEqualTo("RW000123");
        assertThat(s.get(1).ticketId()).isNull();
    }

    @Test
    void badParams_are400() {
        TimelineService service = new TimelineService(mock(), mock(), mock(), mock(), Clock.systemUTC());
        for (int days : new int[] {6, 32}) {
            assertThatThrownBy(() -> service.get(null, days, null, null, null, null, 1, 30))
                    .isInstanceOf(ApiException.class).hasMessage("Xem từ 7 đến 31 ngày");
        }
        assertThatThrownBy(() -> service.get(null, 14, null, null, null, null, 1, 101))
                .isInstanceOf(ApiException.class);
    }
}
