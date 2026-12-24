package com.rentwear.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import com.rentwear.config.TimeConfig;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.order.OrderService;

/** Câu SQL chọn đơn kiểm bằng check.sh trên Postgres; ở đây các câu đó trả mọi đơn, để thấy job tự xét lại điều kiện. */
class OrderJobsTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-24");

    private final RentalOrderRepository orderRepository = mock();
    private final OrderExpiryService expiry = mock();
    private final OrderService orderService = mock();
    private final OrderEventService events = mock();
    private final AppNotifier notifier = mock();
    private final RentalPolicies policies = mock();
    private final PlatformTransactionManager txManager = mock();
    private final OrderJobs jobs;
    private final Map<Long, RentalOrder> orders = new TreeMap<>();

    OrderJobsTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        jobs = new OrderJobs(orderRepository, expiry, orderService, events, notifier, new RentalDates(clock, policies),
                policies, clock, txManager);
    }

    @BeforeEach
    void setUp() {
        given(policies.noShowFeePercent()).willReturn(100);
        given(orderRepository.findWithLockById(anyLong()))
                .willAnswer(inv -> Optional.ofNullable(orders.get(inv.<Long>getArgument(0))));
        given(orderRepository.findNewlyOverdueIds(any(), anyLong(), anyInt()))
                .willAnswer(inv -> after(inv.getArgument(1), inv.getArgument(2)));
        given(orderRepository.findUnpaidNoShowIds(any(), any(), anyLong(), anyInt()))
                .willAnswer(inv -> after(inv.getArgument(2), inv.getArgument(3)));
        given(orderRepository.findPaidNoShowIds(any(), anyLong(), anyInt()))
                .willAnswer(inv -> after(inv.getArgument(1), inv.getArgument(2)));
        // Như OrderService thật: đơn không còn CONFIRMED sau khi hủy
        willAnswer(inv -> {
            inv.<RentalOrder>getArgument(0).setStatus(RentalOrderStatus.CANCELLED);
            return null;
        }).given(orderService).cancelNoShow(any(), any(), anyLong(), anyLong());
    }

    private List<Long> after(long id, int limit) {
        return orders.keySet().stream().filter(k -> k > id).limit(limit).toList();
    }

    private RentalOrder order(long id, RentalOrderStatus status, int startIn, int endIn) {
        RentalOrder o = new RentalOrder();
        o.setId(id);
        o.setStatus(status);
        o.setStartDate(TODAY.plusDays(startIn));
        o.setEndDate(TODAY.plusDays(endIn));
        o.setRentalFee(1_234_567L);
        o.setDepositAmount(3_000_000L);
        o.setTotalAmount(4_234_567L);
        o.setPaidAt(NOW.minusSeconds(86_400));
        orders.put(id, o);
        return o;
    }

    private RentalOrder cod(long id, int startIn, int endIn) {
        RentalOrder o = order(id, RentalOrderStatus.CONFIRMED, startIn, endIn);
        o.setPayOnPickup(true);
        o.setPaidAt(null);
        return o;
    }

    @Test
    void markOverdue_onlyLatePickedUpOrders_secondRunChangesNothing() {
        RentalOrder late = order(1, RentalOrderStatus.PICKED_UP, -5, -2);
        RentalOrder lastDay = order(2, RentalOrderStatus.PICKED_UP, -2, 0);
        RentalOrder returned = order(3, RentalOrderStatus.RETURNED, -5, -2);

        assertThat(jobs.markOverdue()).isEqualTo(1);

        assertThat(late.getOverdueSince()).isEqualTo("2026-12-23");
        assertThat(late.getUpdatedAt()).isEqualTo(NOW);
        assertThat(lastDay.getOverdueSince()).isNull();
        assertThat(returned.getOverdueSince()).isNull();
        assertThat(jobs.markOverdue()).isZero();
        verify(events, times(1)).log(1L, OrderEventType.OVERDUE, "Quá hạn trả từ 23/12", null);
        verify(notifier, times(1)).publish(NotificationKind.ORDER_OVERDUE, 1L);
        verifyNoMoreInteractions(events);
    }

    @Test
    void unpaidNoShow_graceDays_orEndDatePassed() {
        given(policies.codPickupGraceDays()).willReturn(2);
        RentalOrder overGrace = cod(1, -3, 1);
        RentalOrder inGrace = cod(2, -2, 1);
        RentalOrder endPassedInGrace = cod(3, -1, -1);
        RentalOrder paid = order(4, RentalOrderStatus.CONFIRMED, -9, -8);
        RentalOrder collected = cod(5, -9, -8);
        collected.setPaidAt(NOW);

        assertThat(jobs.cancelUnpaidNoShows()).isEqualTo(2);
        assertThat(jobs.cancelUnpaidNoShows()).isZero();

        verify(orderService).cancelNoShow(overGrace, "Khách không tới nhận đồ (trả khi nhận)", 0, 0);
        verify(orderService).cancelNoShow(endPassedInGrace, "Khách không tới nhận đồ (trả khi nhận)", 0, 0);
        verifyNoMoreInteractions(orderService);
        assertThat(List.of(inGrace, paid, collected))
                .allSatisfy(o -> assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED));
        verify(orderRepository, times(2)).findUnpaidNoShowIds(TODAY.minusDays(2), TODAY, 0, OrderJobs.BATCH);
    }

    @Test
    void paidNoShow_feeByPolicyRoundedDown_restRefunded() {
        RentalOrder late = order(1, RentalOrderStatus.CONFIRMED, -3, -1);
        order(2, RentalOrderStatus.CONFIRMED, -3, 0);
        cod(3, -3, -1);
        order(4, RentalOrderStatus.PICKED_UP, -3, -1);

        assertThat(jobs.cancelPaidNoShows()).isEqualTo(1);
        assertThat(jobs.cancelPaidNoShows()).isZero();
        verify(orderService).cancelNoShow(late, "Khách không tới nhận đồ", 1_234_000, 3_000_567);
        verifyNoMoreInteractions(orderService);

        given(policies.noShowFeePercent()).willReturn(50);
        RentalOrder half = order(5, RentalOrderStatus.CONFIRMED, -3, -1);
        assertThat(jobs.cancelPaidNoShows()).isEqualTo(1);
        verify(orderService).cancelNoShow(half, "Khách không tới nhận đồ", 617_000, 3_617_567);
        // Event NO_SHOW do OrderService ghi, job không ghi thêm
        verifyNoInteractions(events);
    }

    @Test
    void paidNoShow_discountedOrder_feeOnNetRentalFee() {
        RentalOrder o = order(1, RentalOrderStatus.CONFIRMED, -3, -1);
        o.setVoucherCode("CHAOBAN");
        o.setDiscountAmount(234_567L);
        o.setTotalAmount(4_000_000L);
        given(policies.noShowFeePercent()).willReturn(50);

        assertThat(jobs.cancelPaidNoShows()).isEqualTo(1);

        // 50% của 1.000.000 thực thu, không phải của 1.234.567
        verify(orderService).cancelNoShow(o, "Khách không tới nhận đồ", 500_000, 3_500_000);
    }

    /** 250 đơn không còn hợp lệ: đi hết 3 lô rồi dừng, không lấy lại mãi; mỗi lô một transaction REQUIRES_NEW. */
    @Test
    void batches_moveForwardEvenWhenNothingChanges() {
        for (long id = 1; id <= 250; id++) {
            order(id, RentalOrderStatus.COMPLETED, -5, -2);
        }

        assertThat(jobs.markOverdue()).isZero();

        for (long afterId : new long[] {0, 100, 200}) {
            verify(orderRepository).findNewlyOverdueIds(TODAY, afterId, 100);
        }
        verify(orderRepository, times(3)).findNewlyOverdueIds(any(), anyLong(), anyInt());
        ArgumentCaptor<TransactionDefinition> tx = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(txManager, times(3)).getTransaction(tx.capture());
        assertThat(tx.getAllValues()).allSatisfy(d -> assertThat(d.getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }

    @Test
    void orderFails_batchRolledBack_jobThrows() {
        order(1, RentalOrderStatus.CONFIRMED, -3, -1);
        willThrow(new IllegalStateException("hỏng")).given(orderService)
                .cancelNoShow(any(), any(), anyLong(), anyLong());

        assertThatThrownBy(jobs::cancelPaidNoShows).hasMessage("hỏng");

        verify(txManager).rollback(any());
        verify(txManager, never()).commit(any());
    }

    @Test
    void expirePending_returnsExpiredCount() {
        given(expiry.expireOverdue()).willReturn(4);
        assertThat(jobs.expirePending()).isEqualTo(4);
    }
}
