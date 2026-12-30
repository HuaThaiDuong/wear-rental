package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.maintenance.MaintenanceStatus;
import com.rentwear.maintenance.MaintenanceTicket;
import com.rentwear.maintenance.MaintenanceTicketRepository;
import com.rentwear.maintenance.MaintenanceType;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.ReturnCondition;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.ExtensionService;
import com.rentwear.rental.ops.dto.ReassignReport;
import com.rentwear.rental.ops.dto.ReturnLineRequest;
import com.rentwear.rental.ops.dto.ReturnPreviewDto;
import com.rentwear.rental.ops.dto.ReturnRequest;
import com.rentwear.rental.ops.dto.SettleNowRequest;
import com.rentwear.rental.ops.dto.SettlementDto;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;

class ReturnServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-25T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-25");
    private static final Long STAFF = 2L;

    private final RentalOrderRepository orderRepository = mock();
    private final RentalOrderItemRepository lineRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final MaintenanceTicketRepository ticketRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final UserRepository userRepository = mock();
    private final StaffOrderService staffOrders = mock();
    private final ItemReassignService reassign = mock();
    private final NextBookingService nextBooking = mock();
    private final OrderEventService events = mock();
    private final AppNotifier notifier = mock();
    private final ExtensionService extensions = mock();
    private final RentalPolicies policies = mock();
    private final User staff = new User();
    private final RentalOrder order = new RentalOrder();
    private final List<MaintenanceTicket> tickets = new ArrayList<>();
    private final List<Payment> payments = new ArrayList<>();
    private final ReturnService service;

    ReturnServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        service = new ReturnService(orderRepository, lineRepository, ticketRepository, userRepository, staffOrders,
                new ReturnCalculator(new ReturnFees(policies)), new ItemLocks(itemRepository, mock(EntityManager.class)),
                reassign, nextBooking,
                new OrderSettlementService(orderRepository, paymentRepository, userRepository, events, clock),
                extensions,
                new RentalDates(clock, policies), events, notifier, mock(OrderExpiryService.class),
                new TransactionTemplate(mock(PlatformTransactionManager.class)), clock);
    }

    /** Đơn 2 bộ (dòng 501 bộ 13, dòng 502 bộ 14), mỗi bộ 300.000đ/ngày, cọc 1.500.000đ, trả đúng hạn hôm nay. */
    @BeforeEach
    void setUp() {
        given(policies.lateFeePercentPerDay()).willReturn(50);
        given(policies.maxDamageFeePercent()).willReturn(100);
        given(policies.lostFeePercent()).willReturn(120);
        order.setId(123L);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        order.setDepositAmount(3_000_000L);
        line(501L, 13L, "VS-01");
        line(502L, 14L, "VS-02");
        endDate(TODAY);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
        given(reassign.changeStatusAndReassign(anyLong(), any(), any())).willReturn(report());
        given(ticketRepository.save(any())).willAnswer(inv -> {
            tickets.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        given(paymentRepository.save(any())).willAnswer(inv -> {
            payments.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    private void line(Long id, Long itemId, String code) {
        ProductItem i = new ProductItem();
        i.setId(itemId);
        i.setCode(code);
        i.setStatus(ProductItemStatus.RENTED);
        given(itemRepository.findWithLockById(itemId)).willReturn(Optional.of(i));
        RentalOrderItem l = new RentalOrderItem();
        l.setId(id);
        l.setOrder(order);
        l.setProductItem(i);
        l.setPricePerDay(300_000L);
        l.setDepositAmount(1_500_000L);
        order.getItems().add(l);
    }

    private void endDate(LocalDate end) {
        order.setEndDate(end);
        order.getItems().forEach(l -> l.setEndDate(end));
    }

    private static ReassignReport report(ReassignReport.Failed... failed) {
        return new ReassignReport(new ArrayList<>(), new ArrayList<>(List.of(failed)));
    }

    private static ReturnLineRequest item(long lineId, String condition) {
        return new ReturnLineRequest(lineId, condition, null, null);
    }

    private static ReturnLineRequest damaged(long lineId, Long fee, String note) {
        return new ReturnLineRequest(lineId, "DAMAGED", fee, note);
    }

    private static ReturnRequest request(ReturnLineRequest... items) {
        return new ReturnRequest(List.of(items), null, null);
    }

    private void giveBack(ReturnLineRequest... items) {
        service.returnItems(123L, STAFF, request(items));
    }

    private RentalOrderItem line(int index) {
        return order.getItems().get(index);
    }

    private ProductItemStatus itemStatus(int index) {
        return line(index).getProductItem().getStatus();
    }

    @Test
    void partialReturn_thenRest_settlementAddsUpBothTimes() {
        endDate(TODAY.minusDays(2)); // trễ 2 ngày: 300.000 × 50% × 2 = 300.000 mỗi bộ
        given(nextBooking.nextBooking(13L, TODAY)).willReturn(Optional.of(
                new NextBookingService.NextBooking(LocalDate.parse("2026-12-28"), 200L, "RW000200")));

        giveBack(item(501, "GOOD"));

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PICKED_UP);
        assertThat(order.getDepositRefund()).isNull();
        assertThat(payments).isEmpty();
        assertThat(line(0)).satisfies(l -> {
            assertThat(l.getReturnedAt()).isEqualTo(NOW);
            assertThat(l.getReturnCondition()).isEqualTo(ReturnCondition.GOOD);
            assertThat(l.getLateDays()).isEqualTo(2);
            assertThat(l.getLateFee()).isEqualTo(300_000);
            assertThat(l.getDamageFee()).isZero();
            assertThat(l.getInspectedBy()).isSameAs(staff);
            assertThat(l.getActive()).isFalse();
        });
        assertThat(itemStatus(0)).isEqualTo(ProductItemStatus.CLEANING);
        assertThat(line(1).getActive()).isTrue();
        assertThat(itemStatus(1)).isEqualTo(ProductItemStatus.RENTED);
        assertThat(tickets).singleElement().satisfies(t -> {
            assertThat(t.getType()).isEqualTo(MaintenanceType.CLEANING);
            assertThat(t.getStatus()).isEqualTo(MaintenanceStatus.OPEN);
            assertThat(t.getSourceOrderItem()).isSameAs(line(0));
            assertThat(t.getDueDate()).isEqualTo("2026-12-28");
            assertThat(t.getCreatedBy()).isSameAs(staff);
        });
        verify(events).log(123L, OrderEventType.ITEM_RETURNED, "Trả 1/2 bộ: 1 tốt, trễ 2 ngày (phí 300.000đ)", STAFF);
        verify(notifier, never()).publish(any(), any());

        giveBack(damaged(502, 300_000L, "Rách lót tay trái"));

        verify(notifier).publish(NotificationKind.ORDER_RETURNED, 123L);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.RETURNED);
        assertThat(SettlementDto.from(order))
                .isEqualTo(new SettlementDto(3_000_000, 600_000, 300_000, 900_000, 2_100_000, 0));
        assertThat(payments).singleElement().satisfies(p -> {
            assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.DEPOSIT_REFUND);
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(p.getAmount()).isEqualTo(2_100_000);
        });
        verify(reassign).changeStatusAndReassign(14L, ProductItemStatus.REPAIR, STAFF);
        assertThat(tickets.get(1).getType()).isEqualTo(MaintenanceType.REPAIR);
        assertThat(tickets.get(1).getNote()).isEqualTo("Rách lót tay trái");
        assertThatThrownBy(() -> giveBack(item(501, "GOOD"))).hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
    }

    @Test
    void anyReturn_cancelsPendingExtension_afterLock_previewDoesNot() {
        service.preview(123L, request(item(501, "GOOD")));
        verify(extensions, never()).cancelPending(any());

        giveBack(item(501, "GOOD"));

        InOrder order = inOrder(orderRepository, extensions, lineRepository);
        order.verify(orderRepository).findWithLockById(123L);
        order.verify(extensions).cancelPending(123L);
        order.verify(lineRepository).flush();
    }

    @Test
    void returnedLineAgain_409() {
        giveBack(item(501, "GOOD"));

        assertThatThrownBy(() -> giveBack(item(501, "GOOD"), item(502, "GOOD")))
                .hasFieldOrPropertyWithValue("code", "ALREADY_RETURNED");
        assertThat(line(1).getReturnedAt()).isNull();
    }

    @Test
    void previewEqualsReality_andSavesNothing() {
        endDate(TODAY.minusDays(1));
        ReturnRequest req = request(damaged(501, 300_000L, null), item(502, "LOST"));

        ReturnPreviewDto preview = service.preview(123L, req);

        assertThat(line(0).getReturnedAt()).isNull();
        assertThat(itemStatus(0)).isEqualTo(ProductItemStatus.RENTED);
        assertThat(preview.completesOrder()).isTrue();
        assertThat(preview.maxDamageFee()).containsOnlyKeys(501L).containsEntry(501L, 1_500_000L);

        service.returnItems(123L, STAFF, req);

        assertThat(SettlementDto.from(order)).isEqualTo(preview.settlement());
        for (int n = 0; n < 2; n++) {
            RentalOrderItem l = line(n);
            assertThat(preview.lines().get(n)).isEqualTo(new ReturnPreviewDto.Line(l.getId(), l.getProductItem().getCode(),
                    l.getReturnCondition(), l.getLateDays(), l.getLateFee(), l.getDamageFee(),
                    l.getProductItem().getStatus()));
        }
        assertThat(preview.feesSoFar()).isEqualTo(new ReturnPreviewDto.Fees(300_000, 2_100_000));
    }

    @Test
    void partialPreview_noSettlement() {
        ReturnPreviewDto preview = service.preview(123L, request(item(501, "DIRTY")));

        assertThat(preview.completesOrder()).isFalse();
        assertThat(preview.settlement()).isNull();
        assertThat(preview.lines().getFirst().itemStatusAfter()).isEqualTo(ProductItemStatus.CLEANING);
    }

    @Test
    void lost_feeFromPolicy_enteredFeeIgnored_retired_noTicket() {
        giveBack(new ReturnLineRequest(501L, "LOST", 5L, null));

        assertThat(line(0).getDamageFee()).isEqualTo(1_800_000); // 120% cọc
        verify(reassign).changeStatusAndReassign(13L, ProductItemStatus.RETIRED, STAFF);
        assertThat(tickets).isEmpty();
    }

    @Test
    void lost_oldOpenTicketClosed() {
        MaintenanceTicket old = new MaintenanceTicket();
        given(ticketRepository.findFirstByProductItemIdAndStatusIn(eq(13L), any())).willReturn(Optional.of(old));

        giveBack(item(501, "LOST"));

        assertThat(old.getStatus()).isEqualTo(MaintenanceStatus.RETIRED);
        assertThat(old.getCompletedAt()).isEqualTo(NOW);
    }

    @Test
    void feesAboveDeposit_extraFeePending() {
        endDate(TODAY.minusDays(1));

        giveBack(item(501, "LOST"), damaged(502, 1_500_000L, null)); // 1.800.000 + 1.500.000 + trễ 300.000

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.RETURNED);
        assertThat(order.getExtraCharge()).isEqualTo(600_000);
        assertThat(payments).singleElement()
                .satisfies(p -> assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.EXTRA_FEE));
    }

    @Test
    void feesEqualDeposit_completedAtOnce() {
        giveBack(damaged(501, 1_500_000L, null), damaged(502, 1_500_000L, null));

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.COMPLETED);
        assertThat(payments).isEmpty();
    }

    @Test
    void settleNow_onlyWhenOrderCompletes() {
        SettleNowRequest cash = new SettleNowRequest("CASH", "PC-01");
        service.returnItems(123L, STAFF, new ReturnRequest(List.of(item(501, "GOOD")), null, cash));
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PICKED_UP);
        assertThat(payments).isEmpty();

        service.returnItems(123L, STAFF, new ReturnRequest(List.of(item(502, "GOOD")), null, cash));
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.COMPLETED);
        assertThat(payments).singleElement().satisfies(p -> {
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(p.getReference()).isEqualTo("PC-01");
            assertThat(p.getAmount()).isEqualTo(3_000_000);
        });
    }

    @Test
    void returnedEarly_scheduleFreed_noLateFee() {
        endDate(TODAY.plusDays(3));

        giveBack(item(501, "GOOD"));

        assertThat(line(0).getActive()).isFalse();
        assertThat(line(0).getLateDays()).isZero();
        assertThat(line(0).getLateFee()).isZero();
    }

    @Test
    void damageFee_missing_previewIsZeroWithMax_realIs400() {
        ReturnRequest req = request(damaged(501, null, null));

        ReturnPreviewDto preview = service.preview(123L, req);
        assertThat(preview.lines().getFirst().damageFee()).isZero();
        assertThat(preview.maxDamageFee()).containsEntry(501L, 1_500_000L);

        assertThatThrownBy(() -> service.returnItems(123L, STAFF, req))
                .hasFieldOrPropertyWithValue("code", "INVALID_DAMAGE_FEE")
                .hasMessage("Phí hư hỏng từ 1.000đ đến 1.500.000đ");
        assertThat(line(0).getReturnedAt()).isNull();
    }

    @Test
    void damageFee_outOfRange_bothFail() {
        for (long fee : new long[] {-1, 0, 999, 1_500_001}) {
            ReturnRequest req = request(damaged(501, fee, null));
            assertThatThrownBy(() -> service.preview(123L, req)).hasFieldOrPropertyWithValue("code", "INVALID_DAMAGE_FEE");
            assertThatThrownBy(() -> service.returnItems(123L, STAFF, req))
                    .hasFieldOrPropertyWithValue("code", "INVALID_DAMAGE_FEE");
        }
    }

    @Test
    void maxDamageFeeUnderOneThousand_feeZero_noError() {
        given(policies.maxDamageFeePercent()).willReturn(0);

        assertThat(service.preview(123L, request(damaged(501, null, null))).maxDamageFee()).containsEntry(501L, 0L);
        giveBack(damaged(501, 300_000L, null));

        assertThat(line(0).getDamageFee()).isZero();
        assertThat(line(0).getReturnCondition()).isEqualTo(ReturnCondition.DAMAGED);
    }

    @Test
    void openTicketFromBefore_updatedInsteadOfSecondOne() {
        MaintenanceTicket old = new MaintenanceTicket();
        old.setType(MaintenanceType.CLEANING);
        old.setStatus(MaintenanceStatus.IN_PROGRESS);
        old.setStartedAt(NOW.minusSeconds(60));
        old.setNote("Tạo tự động từ trạng thái cũ");
        given(ticketRepository.findFirstByProductItemIdAndStatusIn(eq(13L), any())).willReturn(Optional.of(old));

        giveBack(damaged(501, 200_000L, "Rách vai"));

        assertThat(tickets).containsExactly(old);
        assertThat(old.getType()).isEqualTo(MaintenanceType.REPAIR);
        assertThat(old.getStatus()).isEqualTo(MaintenanceStatus.OPEN);
        assertThat(old.getStartedAt()).isNull();
        assertThat(old.getNote()).isEqualTo("Rách vai");
        assertThat(old.getSourceOrderItem()).isSameAs(line(0));
    }

    @Test
    void twoBrokenItems_allFailedOrdersInEvent_locksBeforeWrites() {
        given(reassign.changeStatusAndReassign(13L, ProductItemStatus.REPAIR, STAFF)).willReturn(report(
                new ReassignReport.Failed(210L, "RW000210", TODAY.plusDays(3), "VS-01", "Hết bộ")));
        given(reassign.changeStatusAndReassign(14L, ProductItemStatus.RETIRED, STAFF)).willReturn(report(
                new ReassignReport.Failed(215L, "RW000215", TODAY.plusDays(5), "VS-02", "Hết bộ")));

        service.returnItems(123L, STAFF, new ReturnRequest(
                List.of(item(502, "LOST"), damaged(501, 300_000L, null)), "Khách xin lỗi", null));

        verify(events).log(123L, OrderEventType.ITEM_RETURNED, "Trả 2/2 bộ: 1 hư hỏng (phí 300.000đ), 1 mất (phí "
                + "1.800.000đ). Chưa đổi được bộ cho đơn RW000215, RW000210. Ghi chú: Khách xin lỗi", STAFF);
        InOrder calls = inOrder(reassign, itemRepository, lineRepository, ticketRepository);
        calls.verify(reassign).lockUpcomingOrders(List.of(14L, 13L));
        calls.verify(itemRepository).findWithLockById(13L);
        calls.verify(itemRepository).findWithLockById(14L);
        calls.verify(lineRepository).flush();
        calls.verify(reassign).changeStatusAndReassign(14L, ProductItemStatus.RETIRED, STAFF);
        calls.verify(reassign).changeStatusAndReassign(13L, ProductItemStatus.REPAIR, STAFF);
        calls.verify(ticketRepository).save(any());
    }

    @Test
    void duplicateLine_400_unknownLine_404_notPickedUp_409() {
        assertThatThrownBy(() -> giveBack(item(501, "GOOD"), item(501, "LOST")))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        assertThatThrownBy(() -> giveBack(item(9, "GOOD"))).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        order.setStatus(RentalOrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.preview(123L, request(item(501, "GOOD"))))
                .hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        verify(lineRepository, never()).flush();
    }
}
