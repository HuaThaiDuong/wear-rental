package com.rentwear.rental.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.rental.cart.CartService;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.user.User;
import com.rentwear.voucher.VoucherService;

class MarkPaidTest {
    private static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");
    private static final LocalDate START = LocalDate.parse("2026-12-20");

    private final RentalOrderRepository orderRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final AvailabilityService availability = mock();
    private final RentalPolicies policies = mock();
    private final OrderEventService events = mock();
    private final AppNotifier notifier = mock();
    private final VoucherService vouchers = mock();
    private final OrderService service;
    private final Product vest = new Product();
    private RentalOrder order;

    MarkPaidTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation, mock(OrderExtensionRepository.class), policies);
        service = new OrderService(orderRepository, mock(CartItemRepository.class), mock(StoreRepository.class),
                paymentRepository, availability, new RentalDates(clock, policies), policies,
                mock(OrderExpiryService.class), cancellation, mapper, mock(CartService.class), vouchers, events,
                notifier, clock);
    }

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        vest.setName("Vest nam 6 cúc dáng ôm");
        vest.setRentCount(7);
        order = twoItemOrder(RentalOrderStatus.PENDING_PAYMENT, vest);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
    }

    static RentalOrder twoItemOrder(RentalOrderStatus status, Product product) {
        RentalOrder o = new RentalOrder();
        o.setId(123L);
        o.setStore(new Store());
        o.setStatus(status);
        o.setStartDate(START);
        o.setEndDate(START.plusDays(2));
        o.setRentalDays(3);
        o.setRentalFee(1_800_000L);
        o.setDepositAmount(3_000_000L);
        o.setTotalAmount(4_800_000L);
        o.setHoldExpiresAt(NOW.minusSeconds(60));
        for (long n = 0; n < 2; n++) {
            ProductItem pi = new ProductItem();
            pi.setId(13L + n);
            pi.setCode("VS-001-DEN-M-0" + (n + 1));
            RentalOrderItem i = new RentalOrderItem();
            i.setId(501L + n);
            i.setOrder(o);
            i.setProduct(product);
            i.setProductItem(pi);
            i.setProductName(product.getName());
            i.setSize(ProductSize.M);
            i.setStartDate(o.getStartDate());
            i.setEndDate(o.getEndDate());
            i.setActive(status != RentalOrderStatus.EXPIRED);
            o.getItems().add(i);
        }
        return o;
    }

    private static Payment cash(long amount) {
        Payment p = new Payment();
        p.setType(PaymentType.CHARGE);
        p.setMethod(PaymentMethod.CASH);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(amount);
        return p;
    }

    @Test
    void pendingOrder_confirmed_paymentPaid_rentCountPlusTwo() {
        Payment p = cash(4_800_000L);

        service.markPaid(123L, p, true);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(order.getPaidAt()).isEqualTo(NOW);
        assertThat(order.getHoldExpiresAt()).isNull();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p.getPaidAt()).isEqualTo(NOW);
        verify(paymentRepository).save(p);
        assertThat(vest.getRentCount()).isEqualTo(9);
        verify(events).log(123L, OrderEventType.PAID, "Khách thanh toán online 4.800.000đ", null);
        verify(notifier).publish(NotificationKind.ORDER_CONFIRMED, 123L);
        verifyNoInteractions(vouchers);
    }

    @Test
    void staffPayment_loggedWithStaffAsActor() {
        User staff = new User();
        staff.setId(2L);
        Payment p = cash(4_800_000L);
        p.setCreatedBy(staff);

        service.markPaid(123L, p, true);

        verify(events).log(123L, OrderEventType.PAYMENT_CONFIRMED, "Thu 4.800.000đ tiền mặt", 2L);
    }

    @Test
    void expiredOrder_itemsStillFree_reactivatedAndConfirmed() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        order.getItems().forEach(i -> i.setActive(false));
        given(availability.isItemFree(anyLong(), eq(START), eq(START.plusDays(2)), eq(123L))).willReturn(true);

        service.markPaid(123L, cash(4_800_000L), true);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(order.getItems()).allSatisfy(i -> assertThat(i.getActive()).isTrue());
        verify(availability).isItemFree(13L, START, START.plusDays(2), 123L);
        verify(availability).isItemFree(14L, START, START.plusDays(2), 123L);
        assertThat(vest.getRentCount()).isEqualTo(9);
        // Tiền về trễ: lượt mã giảm giá bật lại sau khi chắc chắn giữ được đồ
        InOrder o = inOrder(orderRepository, vouchers);
        o.verify(orderRepository).flush();
        o.verify(vouchers).restore(order);
    }

    @Test
    void expiredOrder_itemTaken_staff_itemsUnavailable_nothingChanged() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        order.getItems().forEach(i -> i.setActive(false));
        given(availability.isItemFree(13L, START, START.plusDays(2), 123L)).willReturn(true);
        given(availability.isItemFree(14L, START, START.plusDays(2), 123L)).willReturn(false);
        Payment p = cash(4_800_000L);

        assertThatThrownBy(() -> service.markPaid(123L, p, true))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Đồ của đơn này đã có người khác đặt");
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.EXPIRED);
        assertThat(order.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(paymentRepository, never()).save(any());
        assertThat(vest.getRentCount()).isEqualTo(7);
    }

    @Test
    void expiredOrder_itemTaken_payos_cancelledBySystem_refundsWhatWasPaid() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        order.getItems().forEach(i -> i.setActive(false));
        given(availability.isItemFree(anyLong(), any(), any(), any())).willReturn(false);
        Payment p = cash(2_000L);
        p.setMethod(PaymentMethod.PAYOS);

        service.markPaid(123L, p, false);

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(order.getCancelledBy()).isEqualTo(CancelledBy.SYSTEM);
        assertThat(order.getCancelReason()).isEqualTo(OrderService.LATE_PAYMENT_REASON);
        assertThat(order.getRefundAmount()).isEqualTo(2_000L);
        assertThat(order.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(saved.capture());
        Payment refund = saved.getAllValues().get(1);
        assertThat(refund.getType()).isEqualTo(PaymentType.REFUND);
        assertThat(refund.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(refund.getAmount()).isEqualTo(2_000L);
        assertThat(refund.getPurpose()).isEqualTo(PaymentPurpose.CANCEL_REFUND);
        InOrder log = inOrder(events);
        log.verify(events).log(123L, OrderEventType.PAID, "Khách thanh toán online 2.000đ", null);
        log.verify(events).log(123L, OrderEventType.CANCELLED,
                "Hệ thống hủy đơn: " + OrderService.LATE_PAYMENT_REASON, null);
        verify(notifier).publish(NotificationKind.ORDER_CANCELLED, 123L);
        assertThat(vest.getRentCount()).isEqualTo(7);
        verifyNoInteractions(vouchers); // đơn bị hủy, hoàn tiền: lượt vẫn là đã trả lại
    }

    @Test
    void paymentAlreadyPaid_noop() {
        Payment p = cash(4_800_000L);
        p.setStatus(PaymentStatus.PAID);

        service.markPaid(123L, p, false);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        verify(paymentRepository, never()).save(any());
        verifyNoInteractions(events);
        assertThat(vest.getRentCount()).isEqualTo(7);
    }

    @Test
    void calledAgainWithStaleUnpaidPayment_orderAlreadyConfirmed_rentCountOnce() {
        service.markPaid(123L, cash(4_800_000L), false);
        service.markPaid(123L, cash(4_800_000L), false);
        verify(notifier).publish(NotificationKind.ORDER_CONFIRMED, 123L);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(vest.getRentCount()).isEqualTo(9);
    }

    @Test
    void overlapOnFlush_itemsUnavailable() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        given(availability.isItemFree(anyLong(), any(), any(), any())).willReturn(true);
        willThrow(new DataIntegrityViolationException("violates exclusion constraint \"ex_rental_item_no_overlap\""))
                .given(orderRepository).flush();

        assertThatThrownBy(() -> service.markPaid(123L, cash(4_800_000L), true))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE");
    }

    @Test
    void cancelConfirmedOrder_rentCountMinusTwo_notBelowZero() {
        order.setStatus(RentalOrderStatus.CONFIRMED);
        service.cancel(order, CancelledBy.STAFF, "Khách báo hủy", true, 2L);
        assertThat(vest.getRentCount()).isEqualTo(5);

        vest.setRentCount(1);
        RentalOrder other = twoItemOrder(RentalOrderStatus.CONFIRMED, vest);
        service.cancel(other, CancelledBy.STAFF, "Khách báo hủy", true, 2L);
        assertThat(vest.getRentCount()).isZero();
    }

    @Test
    void cancelPendingOrder_rentCountUnchanged() {
        service.cancel(order, CancelledBy.STAFF, "Khách báo hủy", true, 2L);
        assertThat(vest.getRentCount()).isEqualTo(7);
    }

    private Payment vnpayPaidLate() {
        Payment p = cash(4_800_000L);
        p.setMethod(PaymentMethod.VNPAY);
        service.markPaid(123L, p, false);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(2)).save(saved.capture());
        Payment refund = saved.getAllValues().get(1);
        assertThat(refund.getOrder()).isSameAs(order);
        assertThat(refund.getType()).isEqualTo(PaymentType.REFUND);
        assertThat(refund.getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(refund.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(refund.getAmount()).isEqualTo(4_800_000L);
        assertThat(refund.getCreatedAt()).isEqualTo(NOW);
        assertThat(refund.getPurpose()).isEqualTo(PaymentPurpose.OVERPAY_REFUND);
        assertThat(vest.getRentCount()).isEqualTo(7);
        return refund;
    }

    @Test
    void confirmedOrder_vnpayPaysAgain_overpaid_refundPending() {
        order.setStatus(RentalOrderStatus.CONFIRMED);

        assertThat(vnpayPaidLate().getNote()).isEqualTo("Khách thanh toán VNPay khi đơn đã xác nhận");
        verify(events).log(123L, OrderEventType.PAID,
                "Khách thanh toán online 4.800.000đ khi đơn đã xác nhận, chờ hoàn lại", null);
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        verifyNoInteractions(notifier);
    }

    @Test
    void cancelledOrder_vnpayPaysLate_overpaid_refundPending_orderStaysCancelled() {
        order.setStatus(RentalOrderStatus.CANCELLED);
        order.getItems().forEach(i -> i.setActive(false));

        assertThat(vnpayPaidLate().getNote()).isEqualTo("Khách thanh toán VNPay khi đơn đã hủy");
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(order.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
    }

    @Test
    void unpaidPayOnPickup_vnpayPaysOldLink_notOverpaid_cashCancelled_thenSecondPaymentIsOverpaid() {
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPayOnPickup(true);
        Payment pickup = cash(4_800_000L);
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(pickup));
        Payment link = cash(4_800_000L);
        link.setMethod(PaymentMethod.VNPAY);
        link.setStatus(PaymentStatus.CANCELLED); // hủy lúc khách chọn trả khi nhận đồ

        service.markPaid(123L, link, false);

        assertThat(link.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(pickup.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(order.getPaidAt()).isEqualTo(NOW);
        verify(paymentRepository).save(link); // không có dòng REFUND
        assertThat(vest.getRentCount()).isEqualTo(7);

        // Đã thu đủ rồi, trả lần nữa mới là trả thừa
        Payment again = cash(4_800_000L);
        again.setMethod(PaymentMethod.VNPAY);
        service.markPaid(123L, again, false);
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(3)).save(saved.capture());
        assertThat(saved.getValue().getType()).isEqualTo(PaymentType.REFUND);
    }

    @Test
    void customerCancelsPendingOrder_pendingVnPayLinkCancelled() {
        order.setUserId(3L);
        order.setHoldExpiresAt(NOW.plusSeconds(600));
        Payment link = cash(4_800_000L);
        link.setMethod(PaymentMethod.VNPAY);
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(link));

        service.cancelMine(3L, 123L, null);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(link.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void cancelConfirmedOrder_doesNotTouchPayments() {
        order.setStatus(RentalOrderStatus.CONFIRMED);
        service.cancel(order, CancelledBy.STAFF, "Khách báo hủy", true, 2L);
        verify(paymentRepository, never()).findByOrderIdAndStatus(any(), any());
    }
}
