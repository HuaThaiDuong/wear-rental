package com.rentwear.rental.extension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.product.ProductItem;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.ExtensionPlanner.Swap;
import com.rentwear.rental.extension.dto.ExtensionOptions;
import com.rentwear.rental.extension.dto.StaffExtensionRequest;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

/** Đơn 100 của khách 3: 2 bộ 300.000đ/ngày, 23–25/12 (3 ngày), giảm 100.000đ, cọc 3.000.000đ. Hôm nay 24/12. */
class ExtensionServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final LocalDate END = LocalDate.parse("2026-12-25");
    private static final Long USER = 3L;
    private static final Long STAFF = 2L;

    private final RentalOrderRepository orderRepository = mock();
    private final RentalOrderItemRepository lineRepository = mock();
    private final OrderExtensionRepository extensionRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final UserRepository userRepository = mock();
    private final ExtensionPlanner planner = mock();
    private final StaffOrderService staffOrders = mock();
    private final RentalPolicies policies = mock();
    private final OrderEventService events = mock();
    private final AppNotifier notifier = mock();
    private final OrderExpiryService expiry = mock();
    private final User staff = new User();
    private final List<Payment> payments = new ArrayList<>();
    private final ExtensionService service;
    private RentalOrder order;

    ExtensionServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        service = new ExtensionService(orderRepository, lineRepository, extensionRepository, paymentRepository,
                userRepository, planner, staffOrders, new RentalDates(clock, policies), policies, events, notifier, expiry,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), clock);
    }

    @BeforeEach
    void setUp() {
        given(policies.maxRentalDays()).willReturn(14);
        given(policies.holdMinutes()).willReturn(15);
        // Mỗi lần khóa là một lần đọc lại từ DB, như khi transaction trước bị hủy
        given(orderRepository.findWithLockById(100L)).willAnswer(inv -> Optional.of(order = newOrder()));
        given(orderRepository.findById(100L)).willAnswer(inv -> Optional.of(order));
        willReturn(Optional.of(List.of())).given(planner).plan(any(), any());
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
        given(extensionRepository.saveAndFlush(any())).willAnswer(inv -> {
            OrderExtension e = inv.getArgument(0);
            e.setId(5L);
            return e;
        });
        given(paymentRepository.save(any())).willAnswer(inv -> {
            payments.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        order = newOrder();
    }

    private static RentalOrder newOrder() {
        RentalOrder o = new RentalOrder();
        o.setId(100L);
        o.setUserId(USER);
        o.setStatus(RentalOrderStatus.PICKED_UP);
        o.setStartDate(END.minusDays(2));
        o.setEndDate(END);
        o.setRentalDays(3);
        o.setRentalFee(1_800_000L);
        o.setDiscountAmount(100_000L);
        o.setDepositAmount(3_000_000L);
        o.setTotalAmount(4_700_000L);
        o.setOverdueSince(END.plusDays(1));
        o.getItems().add(line(1L, o, 13L));
        o.getItems().add(line(2L, o, 14L));
        return o;
    }

    private static RentalOrderItem line(Long id, RentalOrder o, Long itemId) {
        ProductItem item = new ProductItem();
        item.setId(itemId);
        item.setCode("VS-" + itemId);
        RentalOrderItem l = new RentalOrderItem();
        l.setId(id);
        l.setOrder(o);
        l.setProductItem(item);
        l.setPricePerDay(300_000L);
        l.setRentalFee(900_000L);
        l.setStartDate(o.getStartDate());
        l.setEndDate(o.getEndDate());
        return l;
    }

    /** Xếp được lịch tới hết ngày last, từ ngày sau đó thì vướng. */
    private void freeUntil(LocalDate last) {
        willAnswer(inv -> inv.<LocalDate>getArgument(1).isAfter(last) ? Optional.empty() : Optional.of(List.of()))
                .given(planner).plan(any(), any());
    }

    private OrderExtension extension(Long id, ExtensionStatus status, int days) {
        OrderExtension e = new OrderExtension();
        e.setId(id);
        e.setOrder(order);
        e.setOldEndDate(END);
        e.setNewEndDate(END.plusDays(days));
        e.setFee(600_000L * days);
        e.setStatus(status);
        return e;
    }

    private static Payment paid(OrderExtension e) {
        Payment p = new Payment();
        p.setExtension(e);
        p.setStatus(PaymentStatus.PAID);
        p.setAmount(e.getFee());
        return p;
    }

    private Payment pendingPaymentOf(OrderExtension e) {
        Payment p = paid(e);
        p.setStatus(PaymentStatus.PENDING);
        given(paymentRepository.findByExtensionIdAndStatus(e.getId(), PaymentStatus.PENDING)).willReturn(List.of(p));
        return p;
    }

    private Swap swap(Long orderId) {
        RentalOrder later = new RentalOrder();
        later.setId(orderId);
        later.setStartDate(END.plusDays(1));
        later.setEndDate(END.plusDays(2));
        ProductItem spare = new ProductItem();
        spare.setId(15L);
        spare.setCode("VS-15");
        return new Swap(line(9L, later, 13L), spare);
    }

    private static StaffExtensionRequest counter(int days, String method) {
        return new StaffExtensionRequest(END.plusDays(days), new ConfirmPaymentRequest(method, " FT123 ", "Khách gọi"));
    }

    private void assertUnchanged() {
        assertThat(order.getEndDate()).isEqualTo(END);
        assertThat(order.getRentalFee()).isEqualTo(1_800_000L);
        assertThat(order.getTotalAmount()).isEqualTo(4_700_000L);
        assertThat(order.getItems()).allSatisfy(i -> assertThat(i.getEndDate()).isEqualTo(END));
    }

    // ---------- Xem trước ----------

    @Test
    void options_limitedByMaxDays_orByLaterOrder() {
        assertThat(service.myOptions(USER, 100L)).isEqualTo(new ExtensionOptions(true, null, END,
                LocalDate.parse("2027-01-05"), 600_000, "Thuê tối đa 14 ngày"));
        verify(expiry).expireOverdue();

        freeUntil(END.plusDays(2));
        assertThat(service.options(100L)).isEqualTo(new ExtensionOptions(true, null, END, END.plusDays(2), 600_000,
                "Từ 28/12 đồ đã có khách khác đặt"));
    }

    @Test
    void options_notAllowed_reasons() {
        freeUntil(END);
        assertThat(service.options(100L)).isEqualTo(
                new ExtensionOptions(false, "Từ 26/12 đồ đã có khách khác đặt", END, null, 600_000, null));

        order.setEndDate(LocalDate.parse("2026-12-23"));
        assertThat(service.options(100L).reason()).isEqualTo("Đơn đã quá hạn trả");
        order.setEndDate(LocalDate.parse("2026-12-24")); // hôm nay là ngày trả: còn gia hạn được
        willReturn(Optional.of(List.of())).given(planner).plan(any(), any());
        assertThat(service.options(100L).allowed()).isTrue();

        order.setStartDate(END.minusDays(13));
        order.setEndDate(END);
        assertThat(service.options(100L).reason()).isEqualTo("Đơn đã thuê tối đa 14 ngày");

        order.setStatus(RentalOrderStatus.CONFIRMED);
        assertThat(service.options(100L)).satisfies(o -> {
            assertThat(o.allowed()).isFalse();
            assertThat(o.reason()).isEqualTo("Chỉ gia hạn được đơn đang thuê");
        });
    }

    @Test
    void options_feeOnlyForItemsNotReturned_otherUser404() {
        order.getItems().get(0).setReturnedAt(NOW);
        assertThat(service.options(100L).feePerDay()).isEqualTo(300_000);
        assertThatThrownBy(() -> service.myOptions(99L, 100L)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    // ---------- Khách tạo yêu cầu ----------

    @Test
    void request_pendingWithExpiry_orderUnchanged() {
        OrderExtension e = service.request(USER, 100L, END.plusDays(2));

        assertThat(e.getStatus()).isEqualTo(ExtensionStatus.PENDING);
        assertThat(e.getOldEndDate()).isEqualTo(END);
        assertThat(e.getNewEndDate()).isEqualTo(END.plusDays(2));
        assertThat(e.getFee()).isEqualTo(1_200_000L);
        assertThat(e.getExpiresAt()).isEqualTo(NOW.plusSeconds(15 * 60));
        assertThat(e.getCreatedBy()).isNull();
        assertUnchanged();
    }

    @Test
    void request_replacesOldPending_flushedBeforeInsert() {
        OrderExtension old = extension(4L, ExtensionStatus.PENDING, 1);
        Payment oldPayment = pendingPaymentOf(old);
        given(extensionRepository.findByOrderIdAndStatus(100L, ExtensionStatus.PENDING)).willReturn(List.of(old));

        service.request(USER, 100L, END.plusDays(2));

        assertThat(old.getStatus()).isEqualTo(ExtensionStatus.CANCELLED);
        assertThat(oldPayment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        InOrder inOrder = inOrder(extensionRepository);
        inOrder.verify(extensionRepository).flush();
        inOrder.verify(extensionRepository).saveAndFlush(any());
    }

    @Test
    void request_errors() {
        freeUntil(END.plusDays(2));
        assertThatThrownBy(() -> service.request(99L, 100L, END.plusDays(1)))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThatThrownBy(() -> service.request(USER, 100L, END))
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasFieldOrPropertyWithValue("code", "INVALID_DATES");
        assertThatThrownBy(() -> service.request(USER, 100L, END.plusDays(3)))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "EXTENSION_UNAVAILABLE")
                .hasMessage("Chỉ gia hạn được tới 27/12/2026");
        freeUntil(END);
        assertThatThrownBy(() -> service.request(USER, 100L, END.plusDays(1)))
                .hasFieldOrPropertyWithValue("code", "EXTENSION_NOT_ALLOWED")
                .hasMessage("Từ 26/12 đồ đã có khách khác đặt");
        verify(extensionRepository, never()).saveAndFlush(any());
    }

    // ---------- Tiền về ----------

    @Test
    void settle_movesDatesAndMoney_onlyLinesNotReturned() {
        RentalOrderItem returned = order.getItems().get(0);
        returned.setReturnedAt(NOW);
        OrderExtension e = extension(5L, ExtensionStatus.PENDING, 2);
        e.setFee(600_000L);

        service.settle(order, e, paid(e), false);

        assertThat(e.getStatus()).isEqualTo(ExtensionStatus.APPLIED);
        assertThat(e.getAppliedAt()).isEqualTo(NOW);
        assertThat(order.getEndDate()).isEqualTo(END.plusDays(2));
        assertThat(order.getRentalDays()).isEqualTo(5);
        assertThat(order.getRentalFee()).isEqualTo(2_400_000L);
        assertThat(order.getTotalAmount()).isEqualTo(5_300_000L);
        assertThat(order.getDiscountAmount()).isEqualTo(100_000L);
        assertThat(order.getDepositAmount()).isEqualTo(3_000_000L);
        assertThat(order.getOverdueSince()).isNull();
        assertThat(returned.getEndDate()).isEqualTo(END);
        assertThat(returned.getRentalFee()).isEqualTo(900_000L);
        assertThat(order.getItems().get(1).getEndDate()).isEqualTo(END.plusDays(2));
        assertThat(order.getItems().get(1).getRentalFee()).isEqualTo(1_500_000L);
        verify(events).log(100L, OrderEventType.EXTENDED,
                "Gia hạn từ 25/12/2026 tới 27/12/2026, thu 600.000đ (khách thanh toán online)", null);
        verify(notifier).publish(NotificationKind.ORDER_EXTENDED, 5L);
        assertThat(payments).isEmpty();
    }

    @Test
    void settle_locksLaterOrdersAscending_replans_swaps_flushes_thenMovesDates() {
        Swap swap = swap(101L);
        given(lineRepository.findExtensionBlockingOrderIds(100L, END.plusDays(1))).willReturn(List.of(101L, 102L));
        given(planner.plan(order, END.plusDays(1))).willReturn(Optional.of(List.of(swap)));
        willAnswer(inv -> {
            // Lúc ghi đổi bộ, đơn gia hạn chưa được dời ngày
            assertThat(swap.line().getProductItem()).isSameAs(swap.to());
            assertUnchanged();
            return null;
        }).given(lineRepository).flush();
        OrderExtension e = extension(5L, ExtensionStatus.PENDING, 1);

        service.settle(order, e, paid(e), false);

        assertThat(order.getEndDate()).isEqualTo(END.plusDays(1));
        InOrder inOrder = inOrder(orderRepository, planner, events, lineRepository);
        inOrder.verify(orderRepository).findWithLockById(101L);
        inOrder.verify(orderRepository).findWithLockById(102L);
        inOrder.verify(planner).plan(order, END.plusDays(1));
        inOrder.verify(events).log(101L, OrderEventType.ITEM_SWAPPED, "Đổi VS-13 → VS-15", null);
        inOrder.verify(lineRepository).flush();
        inOrder.verify(orderRepository).flush();
    }

    @Test
    void settle_planHitsOrderNotLocked_retryable() {
        given(planner.plan(order, END.plusDays(1))).willReturn(Optional.of(List.of(swap(101L))));
        OrderExtension e = extension(5L, ExtensionStatus.PENDING, 1);

        assertThatThrownBy(() -> service.settle(order, e, paid(e), false))
                .isInstanceOfSatisfying(RuntimeException.class, x -> assertThat(ExtensionService.retryable(x)).isTrue());
        assertUnchanged();
    }

    @Test
    void settle_oldLinkPaid_expiredOrCancelled_stillApplied_otherPendingCancelled() {
        for (ExtensionStatus old : List.of(ExtensionStatus.EXPIRED, ExtensionStatus.CANCELLED)) {
            order = newOrder();
            OrderExtension other = extension(6L, ExtensionStatus.PENDING, 3);
            Payment otherPayment = pendingPaymentOf(other);
            given(extensionRepository.findByOrderIdAndStatus(100L, ExtensionStatus.PENDING)).willReturn(List.of(other));
            OrderExtension e = extension(5L, old, 1);

            service.settle(order, e, paid(e), false);

            assertThat(e.getStatus()).isEqualTo(ExtensionStatus.APPLIED);
            assertThat(order.getEndDate()).isEqualTo(END.plusDays(1));
            assertThat(other.getStatus()).isEqualTo(ExtensionStatus.CANCELLED);
            assertThat(otherPayment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        }
    }

    private void assertFailed(OrderExtension e, String reason) {
        LocalDate end = order.getEndDate();
        payments.clear();
        service.settle(order, e, paid(e), false);

        assertThat(e.getStatus()).isEqualTo(ExtensionStatus.FAILED);
        assertThat(e.getFailReason()).isEqualTo(reason);
        assertThat(e.getAppliedAt()).isNull();
        assertThat(order.getEndDate()).isEqualTo(end);
        assertThat(order.getTotalAmount()).isEqualTo(4_700_000L);
        assertThat(payments).singleElement().satisfies(p -> {
            assertThat(p.getOrder()).isSameAs(order);
            assertThat(p.getType()).isEqualTo(PaymentType.REFUND);
            assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.OVERPAY_REFUND);
            assertThat(p.getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(p.getAmount()).isEqualTo(e.getFee());
        });
    }

    @Test
    void settle_cannotExtendAnyMore_failedWithRefund() {
        willReturn(Optional.empty()).given(planner).plan(any(), any());
        assertFailed(extension(5L, ExtensionStatus.PENDING, 1), ExtensionService.TAKEN);
        verify(notifier).publish(NotificationKind.EXTENSION_FAILED, 5L);
        verify(events).log(eq(100L), eq(OrderEventType.EXTENSION_FAILED), any(), eq(null));

        willReturn(Optional.of(List.of())).given(planner).plan(any(), any());
        order.getItems().get(0).setReturnedAt(NOW); // trả bớt một bộ rồi mới trả link cũ
        assertFailed(extension(6L, ExtensionStatus.CANCELLED, 1), "Số bộ đang thuê đã thay đổi");

        order = newOrder();
        order.setEndDate(END.plusDays(1));
        assertFailed(extension(7L, ExtensionStatus.CANCELLED, 2), "Ngày trả của đơn đã thay đổi");

        order = newOrder();
        order.setStatus(RentalOrderStatus.RETURNED);
        assertFailed(extension(8L, ExtensionStatus.CANCELLED, 1), "Đơn không còn đang thuê");

        order = newOrder();
        order.setEndDate(LocalDate.parse("2026-12-21"));
        OrderExtension late = extension(9L, ExtensionStatus.EXPIRED, 1);
        late.setOldEndDate(LocalDate.parse("2026-12-21"));
        late.setNewEndDate(LocalDate.parse("2026-12-23"));
        assertFailed(late, "Đã qua ngày trả mới");
        verify(notifier, never()).publish(eq(NotificationKind.ORDER_EXTENDED), any());
    }

    @Test
    void settle_giveUp_failedWithoutPlanning() {
        OrderExtension e = extension(5L, ExtensionStatus.PENDING, 1);
        service.settle(order, e, paid(e), true);
        assertThat(e.getStatus()).isEqualTo(ExtensionStatus.FAILED);
        assertThat(payments).hasSize(1);
        verifyNoInteractions(planner);
        assertUnchanged();
    }

    // ---------- Tại quầy ----------

    @Test
    void counter_paidNow_applied_customerPendingCancelled() {
        OrderExtension pending = extension(4L, ExtensionStatus.PENDING, 3);
        Payment pendingPayment = pendingPaymentOf(pending);
        given(extensionRepository.findByOrderIdAndStatus(100L, ExtensionStatus.PENDING)).willReturn(List.of(pending));

        service.extendAtCounter(100L, STAFF, counter(2, "CASH"));

        verify(expiry).expireOverdue();
        verify(extensionRepository).saveAndFlush(org.mockito.ArgumentMatchers.argThat(e ->
                e.getStatus() == ExtensionStatus.APPLIED && e.getCreatedBy() == staff && NOW.equals(e.getAppliedAt())
                        && e.getOldEndDate().equals(END) && e.getNewEndDate().equals(END.plusDays(2))
                        && e.getFee() == 1_200_000L && e.getExpiresAt() == null));
        assertThat(payments).singleElement().satisfies(p -> {
            assertThat(p.getType()).isEqualTo(PaymentType.CHARGE);
            assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.EXTENSION);
            assertThat(p.getExtension().getId()).isEqualTo(5L);
            assertThat(p.getMethod()).isEqualTo(PaymentMethod.CASH);
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(p.getAmount()).isEqualTo(1_200_000L);
            assertThat(p.getPaidAt()).isEqualTo(NOW);
            assertThat(p.getCreatedBy()).isSameAs(staff);
            assertThat(p.getProcessedBy()).isSameAs(staff);
            assertThat(p.getReference()).isEqualTo("FT123");
            assertThat(p.getNote()).isEqualTo("Khách gọi");
        });
        assertThat(pending.getStatus()).isEqualTo(ExtensionStatus.CANCELLED);
        assertThat(pendingPayment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(order.getEndDate()).isEqualTo(END.plusDays(2));
        assertThat(order.getTotalAmount()).isEqualTo(5_900_000L);
        verify(events).log(100L, OrderEventType.EXTENDED,
                "Gia hạn từ 25/12/2026 tới 27/12/2026, thu 1.200.000đ tiền mặt", STAFF);
        verify(notifier).publish(NotificationKind.ORDER_EXTENDED, 5L);
        verify(staffOrders).detail(order);
    }

    private void assertCounterRejected(int days, String code, String message) {
        assertThatThrownBy(() -> service.extendAtCounter(100L, STAFF, counter(days, "CASH")))
                .hasFieldOrPropertyWithValue("code", code).hasMessage(message);
        verify(extensionRepository, never()).saveAndFlush(any());
        assertThat(payments).isEmpty();
    }

    @Test
    void counter_errors_nothingSaved() {
        freeUntil(END.plusDays(2));
        assertCounterRejected(0, "INVALID_DATES", "Ngày trả mới phải sau ngày trả hiện tại (25/12/2026)");
        assertCounterRejected(3, "EXTENSION_UNAVAILABLE", "Chỉ gia hạn được tới 27/12/2026");
        willReturn(Optional.of(List.of())).given(planner).plan(any(), any());
        assertCounterRejected(12, "EXTENSION_UNAVAILABLE", "Chỉ gia hạn được tới 05/01/2027"); // quá 14 ngày
        freeUntil(END);
        assertCounterRejected(1, "EXTENSION_NOT_ALLOWED", "Từ 26/12 đồ đã có khách khác đặt");
        RentalOrder overdue = newOrder();
        overdue.setEndDate(LocalDate.parse("2026-12-23"));
        given(orderRepository.findWithLockById(100L)).willReturn(Optional.of(overdue));
        assertCounterRejected(3, "EXTENSION_NOT_ALLOWED", "Đơn đã quá hạn trả");
        verifyNoInteractions(notifier);
    }

    @Test
    void counter_lostRace_retriesWholeTransaction_then409() {
        DataIntegrityViolationException overlap = new DataIntegrityViolationException("x", new RuntimeException(
                "ERROR: conflicting key value violates exclusion constraint \"ex_rental_item_no_overlap\""));
        willAnswer(inv -> {
            throw overlap;
        }).willDoNothing().given(lineRepository).flush();
        service.extendAtCounter(100L, STAFF, counter(1, "CASH"));
        verify(orderRepository, times(2)).findWithLockById(100L);
        assertThat(order.getEndDate()).isEqualTo(END.plusDays(1));
        payments.clear();

        willAnswer(inv -> {
            throw overlap;
        }).given(lineRepository).flush();
        assertThatThrownBy(() -> service.extendAtCounter(100L, STAFF, counter(1, "CASH")))
                .hasFieldOrPropertyWithValue("code", "EXTENSION_UNAVAILABLE");
        verify(orderRepository, times(5)).findWithLockById(anyLong());
        assertThat(payments).isEmpty();
    }

    @Test
    void retryable_onlyConflicts() {
        assertThat(ExtensionService.retryable(new CannotAcquireLockException("deadlock detected"))).isTrue();
        assertThat(ExtensionService.retryable(new DataIntegrityViolationException("payments_amount_check"))).isFalse();
        assertThat(ExtensionService.retryable(new IllegalStateException())).isFalse();
    }
}
