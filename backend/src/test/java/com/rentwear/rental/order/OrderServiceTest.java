package com.rentwear.rental.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.rentwear.common.ApiException;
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
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.cart.CartItem;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.rental.cart.CartService;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.dto.CheckoutRequest;
import com.rentwear.rental.order.dto.OrderDto;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;
import com.rentwear.voucher.VoucherService;

class OrderServiceTest {
    private static final Long USER = 3L;
    // Hôm nay 16/12/2026 10:00 giờ VN
    private static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");
    private static final LocalDate START = LocalDate.parse("2026-12-20");
    private static final LocalDate END = LocalDate.parse("2026-12-22");

    private final RentalOrderRepository orderRepository = mock();
    private final CartItemRepository cartItemRepository = mock();
    private final StoreRepository storeRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final AvailabilityService availability = mock();
    private final OrderExpiryService expiry = mock();
    private final RentalPolicies policies = mock();
    private final OrderExtensionRepository extensionRepository = mock();
    private final OrderEventService events = mock();
    private final AppNotifier notifier = mock();
    private final VoucherService vouchers = mock();
    private final OrderService service;
    private final Product vest = new Product();

    OrderServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation, extensionRepository, policies);
        service = new OrderService(orderRepository, cartItemRepository, storeRepository, paymentRepository,
                availability, new RentalDates(clock, policies), policies, expiry, cancellation, mapper,
                mock(CartService.class), vouchers, events, notifier, clock);
    }

    @BeforeEach
    void setUp() {
        given(policies.minLeadDays()).willReturn(1);
        given(policies.bookingWindowDays()).willReturn(90);
        given(policies.minRentalDays()).willReturn(1);
        given(policies.maxRentalDays()).willReturn(14);
        given(policies.holdMinutes()).willReturn(15);
        given(policies.freeCancelHours()).willReturn(48);
        given(policies.cancelFeePercent()).willReturn(30);
        given(policies.maxPendingOrders()).willReturn(3);
        given(policies.maxCodOrders()).willReturn(2);
        vest.setId(4L);
        vest.setName("Vest nam 6 cúc dáng ôm");
        vest.setSlug("vest-nam-6-cuc-dang-om");
        vest.setPricePerDay(300_000L);
        vest.setDepositAmount(1_500_000L);
        vest.setStatus(ProductStatus.ACTIVE);
        vest.setRentCount(5);
    }

    private CartItem line(Long id, LocalDate start, LocalDate end, int qty) {
        CartItem c = new CartItem();
        c.setId(id);
        c.setUserId(USER);
        c.setProduct(vest);
        c.setSize(ProductSize.M);
        c.setColor("Đen");
        c.setStartDate(start);
        c.setEndDate(end);
        c.setQuantity(qty);
        return c;
    }

    private void cartHas(CartItem... lines) {
        List<Long> ids = Arrays.stream(lines).map(CartItem::getId).toList();
        given(cartItemRepository.findByIdInAndUserIdOrderByIdAsc(ids, USER)).willReturn(List.of(lines));
    }

    private static List<ProductItem> items(long... ids) {
        return Arrays.stream(ids).mapToObj(id -> {
            ProductItem i = new ProductItem();
            i.setId(id);
            i.setSize(ProductSize.M);
            i.setColor("Đen");
            return i;
        }).toList();
    }

    private static CheckoutRequest request(Long... ids) {
        return new CheckoutRequest(List.of(ids), " Nguyễn Văn A ", "0912.345 678", "Nhận buổi chiều", null);
    }

    @Test
    void checkout_threePendingOrders_tooManyPending() {
        given(orderRepository.countByUserIdAndStatus(USER, RentalOrderStatus.PENDING_PAYMENT)).willReturn(3L);

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L)))
                .hasFieldOrPropertyWithValue("code", "TOO_MANY_PENDING")
                .hasMessage("Bạn đang có 3 đơn chờ thanh toán, hãy thanh toán hoặc hủy bớt");
        InOrder order = inOrder(expiry, orderRepository);
        order.verify(expiry).expireOverdue();
        order.verify(orderRepository).countByUserIdAndStatus(USER, RentalOrderStatus.PENDING_PAYMENT);
        verify(cartItemRepository, never()).findByIdInAndUserIdOrderByIdAsc(any(), any());
    }

    @Test
    void checkout_cartItemOfOtherUser_notFound() {
        given(cartItemRepository.findByIdInAndUserIdOrderByIdAsc(List.of(7L, 99L), USER))
                .willReturn(List.of(line(7L, START, END, 1)));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L, 99L)))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND")
                .hasMessage("Không tìm thấy món trong giỏ");
    }

    @Test
    void checkout_differentDates_datesMismatch() {
        cartHas(line(7L, START, END, 1), line(8L, START, END.plusDays(1), 1));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L, 8L)))
                .hasFieldOrPropertyWithValue("code", "DATES_MISMATCH")
                .hasMessage("Các món trong một đơn phải cùng ngày nhận và ngày trả");
        verify(availability, never()).pickFreeItems(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    void checkout_pickFreeItemsReturnsFewer_itemsUnavailable() {
        cartHas(line(7L, START, END, 2));
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", START, END, 2)).willReturn(items(13));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L)))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Vest nam 6 cúc dáng ôm (M, Đen) chỉ còn 1 bộ trống từ 20/12 đến 22/12");
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void checkout_overlapConstraintOnFlush_itemsUnavailable_cartKept() {
        cartHas(line(7L, START, END, 1));
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", START, END, 1)).willReturn(items(13));
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(orderRepository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("could not execute",
                new RuntimeException("ERROR: conflicting key value violates exclusion constraint "
                        + "\"ex_rental_item_no_overlap\"")));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L)))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Đồ vừa có người khác đặt, vui lòng chọn lại");
        verify(cartItemRepository, never()).deleteAll(any());
    }

    @Test
    void checkout_deadlockOnFlush_itemsUnavailable_cartKept() {
        cartHas(line(7L, START, END, 1));
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", START, END, 1)).willReturn(items(13));
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(orderRepository.saveAndFlush(any())).willThrow(new CannotAcquireLockException("deadlock detected"));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L)))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Đồ vừa có người khác đặt, vui lòng chọn lại");
        verify(cartItemRepository, never()).deleteAll(any());
    }

    @Test
    void checkout_ok_snapshotsPrices_holds15Minutes_deletesCartLines() {
        CartItem cartLine = line(7L, START, END, 2);
        cartHas(cartLine);
        given(orderRepository.countByUserIdAndStatus(USER, RentalOrderStatus.PENDING_PAYMENT)).willReturn(2L);
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", START, END, 2)).willReturn(items(14, 13));
        Store first = new Store();
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(first, new Store()));
        AtomicLong ids = new AtomicLong(500);
        given(orderRepository.saveAndFlush(any())).willAnswer(inv -> {
            RentalOrder o = inv.getArgument(0);
            o.setId(123L);
            o.getItems().forEach(i -> i.setId(ids.incrementAndGet()));
            return o;
        });

        OrderDto dto = service.checkout(USER, "customer@rentwear.test", request(7L));

        ArgumentCaptor<RentalOrder> saved = ArgumentCaptor.forClass(RentalOrder.class);
        verify(orderRepository).saveAndFlush(saved.capture());
        RentalOrder o = saved.getValue();
        assertThat(o.getStore()).isSameAs(first);
        assertThat(o.getUserId()).isEqualTo(USER);
        assertThat(o.getCustomerEmail()).isEqualTo("customer@rentwear.test");
        assertThat(o.getCustomerName()).isEqualTo("Nguyễn Văn A");
        assertThat(o.getCustomerPhone()).isEqualTo("0912345678");
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        assertThat(o.getHoldExpiresAt()).isEqualTo(NOW.plusSeconds(15 * 60));
        assertThat(o.getRentalDays()).isEqualTo(3);
        assertThat(o.getRentalFee()).isEqualTo(1_800_000L);
        assertThat(o.getDepositAmount()).isEqualTo(3_000_000L);
        assertThat(o.getTotalAmount()).isEqualTo(4_800_000L);
        // Chèn theo id bộ đồ tăng dần
        assertThat(o.getItems()).extracting(i -> i.getProductItem().getId()).containsExactly(13L, 14L);
        assertThat(o.getItems()).allSatisfy(i -> {
            assertThat(i.getActive()).isTrue();
            assertThat(i.getRentalFee()).isEqualTo(900_000L);
            assertThat(i.getProductName()).isEqualTo("Vest nam 6 cúc dáng ôm");
        });
        verify(cartItemRepository).deleteAll(List.of(cartLine));
        verify(events).log(123L, OrderEventType.CREATED, "Khách đặt online", null);

        assertThat(dto.code()).isEqualTo("RW000123");
        assertThat(dto.canPay()).isTrue();
        assertThat(dto.items()).hasSize(2);
        assertThat(dto.cancellation().allowed()).isTrue();
    }

    private static CheckoutRequest requestWithCode(String code) {
        return new CheckoutRequest(List.of(7L), "Nguyễn Văn A", "0912345678", null, code);
    }

    @Test
    void checkoutRequest_codeTrimmedUppercased_blankIsNoCode() {
        assertThat(requestWithCode(" chaoban ").voucherCode()).isEqualTo("CHAOBAN");
        assertThat(requestWithCode("  ").voucherCode()).isNull();
    }

    @Test
    void checkout_noCode_voucherServiceNotCalled() {
        checkoutReady();

        OrderDto dto = service.checkout(USER, "a@test", requestWithCode(" "));

        assertThat(dto.voucherCode()).isNull();
        assertThat(dto.totalAmount()).isEqualTo(4_800_000L);
        verifyNoInteractions(vouchers);
    }

    @Test
    void checkout_withCode_locksVoucherBeforeInsert_redeemsAfterOrderHasId() {
        CartItem cartLine = checkoutReady();
        VoucherService.Applied applied = new VoucherService.Applied(null, 100_000L);
        given(vouchers.apply(any(), eq("CHAOBAN"), eq(List.of(cartLine)))).willAnswer(inv -> {
            RentalOrder o = inv.getArgument(0);
            assertThat(o.getUserId()).isEqualTo(USER);
            o.setVoucherCode("CHAOBAN");
            o.setDiscountAmount(100_000L);
            return applied;
        });
        willAnswer(inv -> {
            assertThat(inv.<RentalOrder>getArgument(1).getId()).isEqualTo(123L);
            return null;
        }).given(vouchers).redeem(eq(applied), any());

        OrderDto dto = service.checkout(USER, "a@test", requestWithCode("chaoban"));

        assertThat(dto.voucherCode()).isEqualTo("CHAOBAN");
        assertThat(dto.discountAmount()).isEqualTo(100_000L);
        assertThat(dto.totalAmount()).isEqualTo(4_700_000L);
        InOrder order = inOrder(availability, vouchers, orderRepository);
        order.verify(availability).pickFreeItems(any(), any(), any(), any(), any(), anyInt());
        order.verify(vouchers).apply(any(), any(), any());
        order.verify(orderRepository).saveAndFlush(any());
        order.verify(vouchers).redeem(eq(applied), any());
    }

    @Test
    void checkout_badCode_noOrder_cartKept() {
        checkoutReady();
        given(vouchers.apply(any(), any(), any())).willThrow(
                new ApiException(HttpStatus.CONFLICT, "VOUCHER_NOT_APPLICABLE", "Mã đã hết hạn"));

        assertThatThrownBy(() -> service.checkout(USER, "a@test", requestWithCode("CU")))
                .hasFieldOrPropertyWithValue("code", "VOUCHER_NOT_APPLICABLE");
        verify(orderRepository, never()).saveAndFlush(any());
        verify(cartItemRepository, never()).deleteAll(any());
        verify(vouchers, never()).redeem(any(), any());
    }

    /** Giỏ có dòng 7 (2 bộ), đủ đồ, lưu đơn ra id 123. */
    private CartItem checkoutReady() {
        CartItem cartLine = line(7L, START, END, 2);
        cartHas(cartLine);
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", START, END, 2)).willReturn(items(14, 13));
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(orderRepository.saveAndFlush(any())).willAnswer(inv -> {
            RentalOrder o = inv.getArgument(0);
            o.setId(123L);
            o.getItems().forEach(i -> i.setId(500L + i.getProductItem().getId()));
            return o;
        });
        return cartLine;
    }

    @Test
    void cancel_unpaid_releasesVoucher_paidDoesNot() {
        RentalOrder pending = placed(RentalOrderStatus.PENDING_PAYMENT, START);
        service.cancel(pending, CancelledBy.STAFF, null, true, 2L);
        verify(vouchers).release(pending, NOW);

        // Trả khi nhận đồ, chưa thu tiền: khách hủy và khách không tới nhận
        RentalOrder cod = placed(RentalOrderStatus.CONFIRMED, START);
        cod.setPayOnPickup(true);
        service.cancel(cod, CancelledBy.CUSTOMER, null, false, null);
        verify(vouchers).release(cod, NOW);
        RentalOrder noShow = placed(RentalOrderStatus.CONFIRMED, START);
        noShow.setPayOnPickup(true);
        service.cancelNoShow(noShow, "Không tới nhận", 0, 0);
        verify(vouchers).release(noShow, NOW);

        RentalOrder paid = placed(RentalOrderStatus.CONFIRMED, START);
        paid.setPaidAt(NOW);
        service.cancel(paid, CancelledBy.CUSTOMER, null, false, null);
        verifyNoMoreInteractions(vouchers);
    }

    @Test
    void cancelMine_paidOrderWithVoucher_refundsPaidMinusFeeOnNetRentalFee() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, LocalDate.parse("2026-12-17"));
        o.setPaidAt(NOW);
        o.setVoucherCode("CHAOBAN");
        o.setDiscountAmount(100_000L);
        o.setTotalAmount(4_700_000L);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));

        OrderDto dto = service.cancelMine(USER, 123L, null);

        assertThat(dto.cancelFee()).isEqualTo(510_000L); // 30% của 1.700.000
        assertThat(dto.refundAmount()).isEqualTo(4_700_000L - 510_000L);
        verifyNoInteractions(vouchers);
    }

    private RentalOrder placed(RentalOrderStatus status, LocalDate start) {
        RentalOrder o = new RentalOrder();
        o.setId(123L);
        o.setUserId(USER);
        o.setStore(new Store());
        o.setStatus(status);
        o.setStartDate(start);
        o.setEndDate(start.plusDays(2));
        o.setRentalFee(1_800_000L);
        o.setDepositAmount(3_000_000L);
        o.setTotalAmount(4_800_000L);
        RentalOrderItem i = new RentalOrderItem();
        i.setId(501L);
        i.setOrder(o);
        i.setProduct(vest);
        i.setProductName(vest.getName());
        i.setSize(ProductSize.M);
        i.setActive(true);
        o.getItems().add(i);
        return o;
    }

    @Test
    void cancelMine_paidOrder_freeWindow_refundsAll_releasesItems() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, START);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));

        OrderDto dto = service.cancelMine(USER, 123L, "Đổi lịch cưới");

        assertThat(dto.status()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(dto.cancelledBy()).isEqualTo(CancelledBy.CUSTOMER);
        assertThat(dto.cancelFee()).isZero();
        assertThat(dto.refundAmount()).isEqualTo(4_800_000L);
        assertThat(o.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
        ArgumentCaptor<Payment> refund = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(refund.capture());
        assertThat(refund.getValue().getType()).isEqualTo(PaymentType.REFUND);
        assertThat(refund.getValue().getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(refund.getValue().getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(refund.getValue().getAmount()).isEqualTo(4_800_000L);
        assertThat(refund.getValue().getPurpose()).isEqualTo(PaymentPurpose.CANCEL_REFUND);
        verify(events).log(123L, OrderEventType.CANCELLED, "Khách hủy đơn: Đổi lịch cưới", null);
    }

    @Test
    void cancelMine_paidOrder_afterFreeWindow_fee30Percent() {
        // Nhận 17/12: mốc miễn phí = 0h 15/12 giờ VN, đã qua
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, LocalDate.parse("2026-12-17"));
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));

        OrderDto dto = service.cancelMine(USER, 123L, null);

        assertThat(dto.cancelFee()).isEqualTo(540_000L);
        assertThat(dto.refundAmount()).isEqualTo(4_260_000L);
        verify(events).log(123L, OrderEventType.CANCELLED, "Khách hủy đơn (phí hủy 540.000đ)", null);
    }

    @Test
    void cancelMine_pendingOrder_noRefundPayment() {
        RentalOrder o = placed(RentalOrderStatus.PENDING_PAYMENT, START);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));

        service.cancelMine(USER, 123L, null);

        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(o.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
        verify(paymentRepository, never()).save(any());
        // Khách tự hủy đơn chưa xác nhận: không báo ai
        verify(notifier, never()).publish(any(), any());
    }

    @Test
    void cancel_staffCancelsPendingOrder_customerNotified() {
        service.cancel(placed(RentalOrderStatus.PENDING_PAYMENT, START), CancelledBy.STAFF, "Hết đồ", true, 2L);

        verify(notifier).publish(NotificationKind.ORDER_CANCELLED, 123L);
    }

    @Test
    void cancelMine_otherUsersOrder_notFound() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, START);
        o.setUserId(99L);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));

        assertThatThrownBy(() -> service.cancelMine(USER, 123L, null)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
    }

    @Test
    void cancel_staffWaivesFee_evenOnStartDay() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, LocalDate.parse("2026-12-16"));

        service.cancel(o, CancelledBy.STAFF, "Khách gọi điện báo hủy", true, 2L);

        verify(events).log(123L, OrderEventType.CANCELLED, "Nhân viên hủy đơn: Khách gọi điện báo hủy", 2L);
        verify(notifier).publish(NotificationKind.ORDER_CANCELLED, 123L);

        assertThat(o.getCancelFee()).isZero();
        assertThat(o.getRefundAmount()).isEqualTo(4_800_000L);
        assertThat(o.getCancelledBy()).isEqualTo(CancelledBy.STAFF);
        assertThat(vest.getRentCount()).isEqualTo(4);
    }

    /** Quá ngày trả, CancellationPolicy không cho hủy nữa; phí và số hoàn lấy đúng số người gọi đưa vào. */
    @Test
    void cancelNoShow_paid_givenFee_refundRest_onlyNoShowEvent() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, LocalDate.parse("2026-12-10"));
        o.setPaidAt(NOW.minusSeconds(3600));

        service.cancelNoShow(o, "Khách không tới nhận đồ", 1_800_000, 3_000_000);

        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(o.getCancelledBy()).isEqualTo(CancelledBy.SYSTEM);
        assertThat(o.getCancelReason()).isEqualTo("Khách không tới nhận đồ");
        assertThat(o.getCancelFee()).isEqualTo(1_800_000L);
        assertThat(o.getRefundAmount()).isEqualTo(3_000_000L);
        assertThat(o.getItems()).allSatisfy(i -> assertThat(i.getActive()).isFalse());
        assertThat(vest.getRentCount()).isEqualTo(4);
        ArgumentCaptor<Payment> refund = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(refund.capture());
        assertThat(refund.getValue().getAmount()).isEqualTo(3_000_000L);
        assertThat(refund.getValue().getPurpose()).isEqualTo(PaymentPurpose.CANCEL_REFUND);
        assertThat(refund.getValue().getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(events).log(123L, OrderEventType.NO_SHOW,
                "Hệ thống hủy đơn: Khách không tới nhận đồ (phí hủy 1.800.000đ)", null);
        verifyNoMoreInteractions(events);
    }

    @Test
    void cancelNoShow_unpaidCod_cashCancelled_noRefund() {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, LocalDate.parse("2026-12-15"));
        o.setPayOnPickup(true);
        Payment cash = pending(PaymentMethod.CASH);
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(cash));

        service.cancelNoShow(o, "Khách không tới nhận đồ (trả khi nhận)", 0, 0);

        assertThat(cash.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(o.getRefundAmount()).isZero();
        assertThat(vest.getRentCount()).isEqualTo(4);
        verify(paymentRepository, never()).save(any());
        verify(events).log(123L, OrderEventType.NO_SHOW,
                "Hệ thống hủy đơn: Khách không tới nhận đồ (trả khi nhận)", null);
        verifyNoMoreInteractions(events);
    }

    private RentalOrder payable() {
        RentalOrder o = placed(RentalOrderStatus.PENDING_PAYMENT, START);
        o.setHoldExpiresAt(NOW.plusSeconds(600));
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));
        return o;
    }

    private static Payment pending(PaymentMethod method) {
        Payment p = new Payment();
        p.setMethod(method);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(4_800_000L);
        return p;
    }

    @Test
    void payOnPickup_ok_confirmed_cashPending_vnpayLinkCancelled_rentCountPlusOne() {
        RentalOrder o = payable();
        Payment link = pending(PaymentMethod.VNPAY);
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(link));
        given(orderRepository.countByUserIdAndStatusAndPayOnPickupTrueAndPaidAtIsNull(USER,
                RentalOrderStatus.CONFIRMED)).willReturn(1L);

        OrderDto dto = service.payOnPickup(USER, 123L);

        verify(notifier).publish(NotificationKind.ORDER_CONFIRMED, 123L);
        InOrder calls = inOrder(expiry, orderRepository);
        calls.verify(expiry).expireOverdue();
        calls.verify(orderRepository).findWithLockById(123L);
        assertThat(dto.status()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(dto.payOnPickup()).isTrue();
        assertThat(dto.paidAt()).isNull();
        assertThat(dto.holdExpiresAt()).isNull();
        assertThat(dto.canPay()).isFalse();
        assertThat(dto.cancellation().cancelFee()).isZero();
        assertThat(dto.cancellation().refundAmount()).isZero();
        assertThat(o.getItems()).allSatisfy(i -> assertThat(i.getActive()).isTrue());
        assertThat(link.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(saved.capture());
        Payment cash = saved.getValue();
        assertThat(cash.getType()).isEqualTo(PaymentType.CHARGE);
        assertThat(cash.getPurpose()).isEqualTo(PaymentPurpose.RENTAL);
        assertThat(cash.getMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(cash.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(cash.getAmount()).isEqualTo(4_800_000L);
        assertThat(cash.getNote()).isEqualTo("Thanh toán khi nhận đồ");
        verify(events).log(123L, OrderEventType.PAY_ON_PICKUP, "Khách chọn thanh toán khi nhận đồ", null);
        assertThat(vest.getRentCount()).isEqualTo(6);

        // Bấm đúp: lần hai không tạo thêm gì
        assertThatThrownBy(() -> service.payOnPickup(USER, 123L))
                .hasFieldOrPropertyWithValue("code", "ORDER_NOT_PAYABLE");
        assertThat(vest.getRentCount()).isEqualTo(6);
    }

    @Test
    void payOnPickup_holdExpired_orderNotPayable() {
        RentalOrder o = payable();
        o.setHoldExpiresAt(NOW);

        assertThatThrownBy(() -> service.payOnPickup(USER, 123L))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "ORDER_NOT_PAYABLE");
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void payOnPickup_thirdUnpaidOrder_tooMany() {
        RentalOrder o = payable();
        given(orderRepository.countByUserIdAndStatusAndPayOnPickupTrueAndPaidAtIsNull(USER,
                RentalOrderStatus.CONFIRMED)).willReturn(2L);

        assertThatThrownBy(() -> service.payOnPickup(USER, 123L))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "TOO_MANY_PAY_ON_PICKUP")
                .hasMessage("Bạn đang có 2 đơn chưa thanh toán, hãy thanh toán hoặc hủy bớt "
                        + "trước khi chọn trả khi nhận đồ");
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void payOnPickup_policyZero_storeTurnedCodOff() {
        RentalOrder o = payable();
        given(policies.maxCodOrders()).willReturn(0);

        assertThatThrownBy(() -> service.payOnPickup(USER, 123L))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "TOO_MANY_PAY_ON_PICKUP")
                .hasMessage("Cửa hàng tạm ngừng nhận thanh toán khi nhận đồ");
        assertThat(o.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
    }

    @Test
    void checkout_pendingLimitComesFromPolicy() {
        given(policies.maxPendingOrders()).willReturn(1);
        given(orderRepository.countByUserIdAndStatus(USER, RentalOrderStatus.PENDING_PAYMENT)).willReturn(1L);

        assertThatThrownBy(() -> service.checkout(USER, "a@test", request(7L)))
                .hasFieldOrPropertyWithValue("code", "TOO_MANY_PENDING");
    }

    @Test
    void payOnPickup_otherUsersOrder_notFound() {
        payable().setUserId(99L);
        assertThatThrownBy(() -> service.payOnPickup(USER, 123L)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    private RentalOrder unpaidPickup(LocalDate start, Payment cash) {
        RentalOrder o = placed(RentalOrderStatus.CONFIRMED, start);
        o.setPayOnPickup(true);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(o));
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(cash));
        return o;
    }

    @Test
    void cancelMine_unpaidPayOnPickup_afterFreeWindow_noFee_noRefund_cashCancelled() {
        Payment cash = pending(PaymentMethod.CASH);
        unpaidPickup(LocalDate.parse("2026-12-17"), cash);

        OrderDto dto = service.cancelMine(USER, 123L, null);

        verify(notifier).publish(NotificationKind.ORDER_CANCELLED, 123L);

        assertThat(dto.status()).isEqualTo(RentalOrderStatus.CANCELLED);
        assertThat(dto.cancelFee()).isZero();
        assertThat(dto.refundAmount()).isZero();
        assertThat(cash.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(paymentRepository, never()).save(any());
        assertThat(vest.getRentCount()).isEqualTo(4);
    }

    @Test
    void cancelMine_unpaidPayOnPickup_pickupToday_cancelTooLate() {
        Payment cash = pending(PaymentMethod.CASH);
        unpaidPickup(LocalDate.parse("2026-12-16"), cash);

        assertThatThrownBy(() -> service.cancelMine(USER, 123L, null))
                .hasFieldOrPropertyWithValue("code", "CANCEL_TOO_LATE");
        assertThat(cash.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void cancel_staff_unpaidPayOnPickup_onStartDay_noRefund_cashCancelled() {
        Payment cash = pending(PaymentMethod.CASH);
        RentalOrder o = unpaidPickup(LocalDate.parse("2026-12-16"), cash);

        service.cancel(o, CancelledBy.STAFF, "Khách không tới", true, 2L);

        assertThat(o.getCancelFee()).isZero();
        assertThat(o.getRefundAmount()).isZero();
        assertThat(cash.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void checkout_minLeadDaysZero_pickupToday_ok() {
        LocalDate today = LocalDate.parse("2026-12-16");
        given(policies.minLeadDays()).willReturn(0);
        given(policies.sameDayCutoffHour()).willReturn(18);
        cartHas(line(7L, today, today, 1));
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", today, today, 1)).willReturn(items(13));
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(orderRepository.saveAndFlush(any())).willAnswer(inv -> {
            RentalOrder o = inv.getArgument(0);
            o.setId(123L);
            o.getItems().forEach(i -> i.setId(501L));
            return o;
        });

        OrderDto dto = service.checkout(USER, "a@test", request(7L));

        assertThat(dto.startDate()).isEqualTo(today);
        assertThat(dto.rentalDays()).isEqualTo(1);
        assertThat(dto.payOnPickup()).isFalse();
    }

    @Test
    void parseStatuses_commaList_unknownIs400() {
        assertThat(OrderService.parseStatuses("CANCELLED, EXPIRED,")).containsExactly(RentalOrderStatus.CANCELLED,
                RentalOrderStatus.EXPIRED);
        assertThat(OrderService.parseStatuses(null)).isEmpty();
        assertThatThrownBy(() -> OrderService.parseStatuses("PAID")).hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
    }
}
