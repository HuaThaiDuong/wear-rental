package com.rentwear.rental.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.job.JobRunner;
import com.rentwear.notification.AppNotifier;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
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
import com.rentwear.rental.event.OrderEvent;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.event.dto.OrderEventDto;
import com.rentwear.rental.extension.ExtensionStatus;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.extension.dto.ExtensionDto;
import com.rentwear.rental.ops.dto.SettlementDto;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.rental.staff.dto.StaffOrderRow;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.voucher.VoucherService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

class StaffOrderServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");
    private static final LocalDate START = LocalDate.parse("2026-12-20");
    private static final Long STAFF = 2L;

    private final RentalOrderRepository orderRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final AvailabilityService availability = mock();
    private final OrderExpiryService expiry = mock();
    private final JobRunner jobRunner = mock();
    private final UserRepository userRepository = mock();
    private final EntityManager em = mock();
    private final PlatformTransactionManager txManager = mock();
    @SuppressWarnings("unchecked")
    private final TypedQuery<Payment> paymentQuery = mock();
    @SuppressWarnings("unchecked")
    private final TypedQuery<OrderEvent> eventQuery = mock();
    private final OrderExtensionRepository extensionRepository = mock();
    private final RentalPolicies policies = mock();
    private final StaffOrderService service;
    private final Product vest = new Product();
    // payments của đơn: paymentRepository.save thêm vào, truy vấn payments trả ra
    private final List<Payment> payments = new ArrayList<>();
    private RentalOrder order;

    StaffOrderServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation, extensionRepository, policies);
        OrderService orderService = new OrderService(orderRepository, mock(CartItemRepository.class),
                mock(StoreRepository.class), paymentRepository, availability, new RentalDates(clock, policies),
                policies, expiry, cancellation, mapper, mock(CartService.class), mock(VoucherService.class),
                mock(OrderEventService.class), mock(AppNotifier.class), clock);
        service = new StaffOrderService(orderRepository, userRepository, orderService, mapper, expiry, jobRunner,
                new TransactionTemplate(txManager), em, clock);
    }

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        vest.setSlug("vest-nam-6-cuc-dang-om");
        vest.setName("Vest nam 6 cúc dáng ôm");
        vest.setRentCount(7);
        order = new RentalOrder();
        order.setId(123L);
        order.setUserId(3L);
        order.setStore(new Store());
        order.setStatus(RentalOrderStatus.PENDING_PAYMENT);
        order.setStartDate(START);
        order.setEndDate(START.plusDays(2));
        order.setRentalDays(3);
        order.setRentalFee(1_800_000L);
        order.setDepositAmount(3_000_000L);
        order.setTotalAmount(4_800_000L);
        order.setHoldExpiresAt(NOW.plusSeconds(600));
        for (long n = 0; n < 2; n++) {
            ProductItem pi = new ProductItem();
            pi.setId(13L + n);
            pi.setCode("VS-001-DEN-M-0" + (n + 1));
            pi.setStatus(n == 0 ? ProductItemStatus.AVAILABLE : ProductItemStatus.CLEANING);
            RentalOrderItem i = new RentalOrderItem();
            i.setId(501L + n);
            i.setOrder(order);
            i.setProduct(vest);
            i.setProductItem(pi);
            i.setProductName(vest.getName());
            i.setSize(ProductSize.M);
            i.setActive(true);
            order.getItems().add(i);
        }
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        given(paymentRepository.save(any())).willAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (!payments.contains(p)) {
                payments.add(p);
            }
            return p;
        });
        given(em.createQuery(anyString(), eq(Payment.class))).willReturn(paymentQuery);
        given(paymentQuery.setParameter(anyString(), any())).willReturn(paymentQuery);
        given(paymentQuery.getResultList()).willAnswer(inv -> List.copyOf(payments));
        given(em.createQuery(anyString(), eq(OrderEvent.class))).willReturn(eventQuery);
        given(eventQuery.setParameter(anyString(), any())).willReturn(eventQuery);
        User staff = new User();
        staff.setId(STAFF);
        staff.setFullName("Nhân viên A");
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
    }

    private static ConfirmPaymentRequest cash() {
        return new ConfirmPaymentRequest("CASH", null, "Khách trả tại quầy");
    }

    @Test
    void confirmPayment_pending_confirmed_cashPaymentByStaff_rentCountPlusTwo() {
        StaffOrderDetail d = service.confirmPayment(123L, STAFF, cash());

        assertThat(d.status()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(d.canConfirmPayment()).isFalse();
        assertThat(d.canCancel()).isTrue();
        assertThat(d.payments()).singleElement().satisfies(p -> {
            assertThat(p.type()).isEqualTo(PaymentType.CHARGE);
            assertThat(p.method()).isEqualTo(PaymentMethod.CASH);
            assertThat(p.status()).isEqualTo(PaymentStatus.PAID);
            assertThat(p.amount()).isEqualTo(4_800_000L);
            assertThat(p.note()).isEqualTo("Khách trả tại quầy");
            assertThat(p.createdByName()).isEqualTo("Nhân viên A");
        });
        assertThat(d.items()).extracting(StaffOrderDetail.Item::itemCode)
                .containsExactly("VS-001-DEN-M-01", "VS-001-DEN-M-02");
        assertThat(payments).singleElement()
                .satisfies(p -> assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.RENTAL));
        assertThat(vest.getRentCount()).isEqualTo(9);
        InOrder inOrder = inOrder(expiry, orderRepository);
        inOrder.verify(expiry).expireOverdue();
        inOrder.verify(orderRepository, atLeastOnce()).findWithLockById(123L);
    }

    @Test
    void confirmPayment_twice_secondIs409_onlyOnePaidPayment() {
        service.confirmPayment(123L, STAFF, cash());

        assertThatThrownBy(() -> service.confirmPayment(123L, STAFF, cash()))
                .hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        assertThat(payments).filteredOn(p -> p.getStatus() == PaymentStatus.PAID).hasSize(1);
        assertThat(vest.getRentCount()).isEqualTo(9);
    }

    @Test
    void confirmPayment_expiredOrderItemsFree_confirmed() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        order.getItems().forEach(i -> i.setActive(false));
        given(availability.isItemFree(anyLong(), any(), any(), eq(123L))).willReturn(true);

        StaffOrderDetail d = service.confirmPayment(123L, STAFF, cash());

        assertThat(d.status()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(d.items()).allSatisfy(i -> assertThat(i.active()).isTrue());
    }

    @Test
    void confirmPayment_expiredOrderItemTaken_itemsUnavailable() {
        order.setStatus(RentalOrderStatus.EXPIRED);
        order.getItems().forEach(i -> i.setActive(false));
        given(availability.isItemFree(anyLong(), any(), any(), eq(123L))).willReturn(false);

        assertThatThrownBy(() -> service.confirmPayment(123L, STAFF, cash()))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Đồ của đơn này đã có người khác đặt");
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.EXPIRED);
        assertThat(payments).isEmpty();
    }

    @Test
    void confirmPayment_cancelsPendingPayosPayment() {
        Payment payos = new Payment();
        payos.setMethod(PaymentMethod.PAYOS);
        payos.setStatus(PaymentStatus.PENDING);
        payos.setAmount(4_800_000L);
        payments.add(payos);

        service.confirmPayment(123L, STAFF, new ConfirmPaymentRequest("BANK_TRANSFER", "FT25348123456", null));

        assertThat(payos.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(payments.get(1).getReference()).isEqualTo("FT25348123456");
    }

    @Test
    void confirmPayment_cancelledOrder_invalidStatus() {
        order.setStatus(RentalOrderStatus.CANCELLED);

        assertThatThrownBy(() -> service.confirmPayment(123L, STAFF, cash()))
                .hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void cancel_paidOrder_refundPending_rentCountBack() {
        service.confirmPayment(123L, STAFF, cash());

        StaffOrderDetail d = service.cancel(123L, STAFF, "Khách gọi điện báo hủy");

        assertThat(d.status()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(d.cancelledBy()).isEqualTo(CancelledBy.STAFF);
        assertThat(d.refundAmount()).isEqualTo(4_800_000L);
        assertThat(d.canCancel()).isFalse();
        assertThat(d.payments()).extracting(p -> p.type() + " " + p.status())
                .containsExactly("CHARGE PAID", "REFUND PENDING");
        assertThat(d.items()).allSatisfy(i -> assertThat(i.active()).isFalse());
        assertThat(vest.getRentCount()).isEqualTo(7);
    }

    private Payment unpaidPickup() {
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPayOnPickup(true);
        order.setHoldExpiresAt(null);
        Payment p = new Payment();
        p.setId(9L);
        p.setMethod(PaymentMethod.CASH);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(4_800_000L);
        p.setNote("Thanh toán khi nhận đồ");
        p.setCreatedAt(NOW.minusSeconds(3600));
        payments.add(p);
        return p;
    }

    @Test
    void confirmPayment_payOnPickup_reusesPendingCash_noNewRow_thenNotConfirmableAgain() {
        unpaidPickup();
        assertThat(service.get(123L).canConfirmPayment()).isTrue();

        StaffOrderDetail d = service.confirmPayment(123L, STAFF,
                new ConfirmPaymentRequest("BANK_TRANSFER", "FT25348123456", "Khách chuyển khoản tại quầy"));

        assertThat(d.status()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(d.payOnPickup()).isTrue();
        assertThat(d.paidAt()).isEqualTo(NOW);
        assertThat(d.canConfirmPayment()).isFalse();
        assertThat(d.payments()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo(9L);
            assertThat(p.status()).isEqualTo(PaymentStatus.PAID);
            assertThat(p.method()).isEqualTo(PaymentMethod.BANK_TRANSFER);
            assertThat(p.reference()).isEqualTo("FT25348123456");
            assertThat(p.note()).isEqualTo("Khách chuyển khoản tại quầy");
            assertThat(p.createdByName()).isEqualTo("Nhân viên A");
            assertThat(p.paidAt()).isEqualTo(NOW);
            assertThat(p.createdAt()).isEqualTo(NOW.minusSeconds(3600));
        });
        assertThat(vest.getRentCount()).isEqualTo(7);

        assertThatThrownBy(() -> service.confirmPayment(123L, STAFF, cash()))
                .hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        // Đã thu rồi thì nhân viên hủy phải hoàn đủ
        assertThat(service.cancel(123L, STAFF, "Khách đổi ý").refundAmount()).isEqualTo(4_800_000L);
    }

    private void orderIs(RentalOrderStatus status, LocalDate start, LocalDate end) {
        order.setStatus(status);
        order.setStartDate(start);
        order.setEndDate(end);
    }

    // Hôm nay (NOW) là 16/12
    @Test
    void detail_pickupFlags_followDateAndPayment() {
        LocalDate today = LocalDate.parse("2026-12-16");
        orderIs(RentalOrderStatus.CONFIRMED, today.plusDays(1), today.plusDays(2));
        assertThat(service.get(123L).canPickup()).isFalse();
        orderIs(RentalOrderStatus.CONFIRMED, today.minusDays(2), today.minusDays(1));
        assertThat(service.get(123L).canPickup()).isFalse();

        orderIs(RentalOrderStatus.CONFIRMED, today.minusDays(1), today);
        StaffOrderDetail paid = service.get(123L);
        assertThat(paid.canPickup()).isTrue();
        assertThat(paid.paymentRequiredAtPickup()).isFalse();
        assertThat(paid.canReturn()).isFalse();
        assertThat(paid.overdue()).isFalse();
        assertThat(paid.items()).extracting(StaffOrderDetail.Item::itemReady).containsExactly(true, false);
        assertThat(paid.items()).allSatisfy(i -> assertThat(i.canSwap()).isTrue());

        unpaidPickup();
        assertThat(service.get(123L).paymentRequiredAtPickup()).isTrue();
    }

    @Test
    void detail_canExtend_andExtensions() {
        LocalDate today = LocalDate.parse("2026-12-16");
        given(policies.maxRentalDays()).willReturn(14);
        OrderExtension e = new OrderExtension();
        e.setId(5L);
        e.setOldEndDate(today.minusDays(1));
        e.setNewEndDate(today);
        e.setFee(600_000L);
        e.setStatus(ExtensionStatus.APPLIED);
        e.setExpiresAt(NOW);
        e.setCreatedAt(NOW);
        e.setAppliedAt(NOW);
        given(extensionRepository.findByOrderIdOrderByCreatedAtAscIdAsc(123L)).willReturn(List.of(e));

        orderIs(RentalOrderStatus.PICKED_UP, today.minusDays(2), today);
        order.setRentalDays(13);
        StaffOrderDetail d = service.get(123L);
        assertThat(d.canExtend()).isTrue();
        assertThat(d.extensions()).containsExactly(new ExtensionDto(5L, today.minusDays(1), today, 1, 600_000L,
                ExtensionStatus.APPLIED, null, null, NOW, NOW));

        order.setRentalDays(14);
        assertThat(service.get(123L).canExtend()).isFalse();
        order.setRentalDays(3);
        orderIs(RentalOrderStatus.PICKED_UP, today.minusDays(3), today.minusDays(1));
        assertThat(service.get(123L).canExtend()).isFalse();
        orderIs(RentalOrderStatus.CONFIRMED, today, today.plusDays(1));
        assertThat(service.get(123L).canExtend()).isFalse();
    }

    @Test
    void detail_pickedUpLate_overdue_canReturn_namesAndEvents() {
        orderIs(RentalOrderStatus.PICKED_UP, LocalDate.parse("2026-12-12"), LocalDate.parse("2026-12-14"));
        User staff = userRepository.getReferenceById(STAFF);
        order.setPickedUpBy(staff);
        OrderEvent e = new OrderEvent();
        e.setId(1L);
        e.setType(OrderEventType.PICKED_UP);
        e.setMessage("Giao 2 bộ cho khách");
        e.setActor(staff);
        e.setCreatedAt(NOW);
        given(eventQuery.getResultList()).willReturn(List.of(e));

        StaffOrderDetail d = service.get(123L);

        assertThat(d.overdue()).isTrue();
        assertThat(d.lateDays()).isEqualTo(2);
        assertThat(d.canReturn()).isTrue();
        assertThat(d.canPickup()).isFalse();
        assertThat(d.pickedUpByName()).isEqualTo("Nhân viên A");
        assertThat(d.createdByName()).isNull();
        assertThat(d.items()).allSatisfy(i -> assertThat(i.canSwap()).isFalse());
        assertThat(d.events()).containsExactly(
                new OrderEventDto(1L, OrderEventType.PICKED_UP, "Giao 2 bộ cho khách", "Nhân viên A", NOW));
        StaffOrderRow row = StaffOrderRow.from(order, LocalDate.parse("2026-12-16"));
        assertThat(row.overdue()).isTrue();
        assertThat(row.lateDays()).isEqualTo(2);
        assertThat(row.itemCount()).isEqualTo(2);
    }

    @Test
    void detail_settlement_nullForOldCompletedOrder() {
        order.setStatus(RentalOrderStatus.COMPLETED); // đơn mẫu V17: không có số quyết toán
        assertThat(service.get(123L).settlement()).isNull();

        order.setLateFee(300_000L);
        order.setDamageFee(300_000L);
        order.setDepositRefund(2_400_000L);
        order.setExtraCharge(0L);
        assertThat(service.get(123L).settlement())
                .isEqualTo(new SettlementDto(3_000_000, 300_000, 300_000, 600_000, 2_400_000, 0));
    }

    @Test
    void cancel_unknownOrder_404() {
        assertThatThrownBy(() -> service.cancel(9L, STAFF, "Khách báo hủy")).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    @Test
    void list_badArgs_400_beforeExpiry() {
        LocalDate d = LocalDate.parse("2026-12-20");
        assertThatThrownBy(() -> service.list(null, null, d, d.minusDays(1), "newest", 1, 20))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        assertThatThrownBy(() -> service.list(null, null, null, null, "oldest", 1, 20))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        assertThatThrownBy(() -> service.list(null, null, null, null, "newest", 1, 101))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        assertThatThrownBy(() -> service.list(null, "PAID", null, null, "newest", 1, 20))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        verify(expiry, never()).expireOverdue();
        verify(jobRunner, never()).runIfStale();
    }

    /** Job mở transaction riêng cho từng lô: phải chạy trước khi list mở transaction của nó. */
    @Test
    void list_runsStaleJobs_beforeOpeningTransaction() {
        given(orderRepository.findAll(any(Specification.class), any(Pageable.class))).willReturn(Page.empty());

        service.list(null, null, null, null, "newest", 1, 20);

        InOrder calls = inOrder(jobRunner, txManager, orderRepository);
        calls.verify(jobRunner).runIfStale();
        calls.verify(txManager).getTransaction(any());
        calls.verify(orderRepository).findAll(any(Specification.class), any(Pageable.class));
    }
}
