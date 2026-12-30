package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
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
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.rental.cart.CartService;
import com.rentwear.rental.event.OrderEvent;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.ops.dto.WalkInRequest;
import com.rentwear.rental.ops.dto.WalkInRequest.Customer;
import com.rentwear.rental.ops.dto.WalkInRequest.Line;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;
import com.rentwear.voucher.VoucherService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

/** OrderService, StaffOrderService, PickupService thật trên repository giả: kiểm cả luồng tạo → thu tiền → giao. */
class WalkInServiceTest {
    // 20:00 giờ VN: đã quá giờ chốt nhận trong ngày, đơn tại quầy vẫn nhận được hôm nay
    private static final Instant NOW = Instant.parse("2026-12-22T13:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");
    private static final LocalDate END = TODAY.plusDays(2);
    private static final Long STAFF = 2L;
    private static final String PHONE = "0987654321";

    private final UserRepository userRepository = mock();
    private final ProductRepository productRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final AvailabilityService availability = mock();
    private final RentalOrderRepository orderRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final StoreRepository storeRepository = mock();
    private final OrderEventService events = mock();
    private final OrderExpiryService expiry = mock();
    private final EntityManager em = mock();
    private final WalkInService service;
    private final Product vest = new Product();
    private final Map<Long, ProductItem> items = new TreeMap<>();
    private final List<Payment> payments = new ArrayList<>();
    private RentalOrder saved;

    @SuppressWarnings("unchecked")
    WalkInServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        RentalPolicies policies = mock();
        given(policies.minLeadDays()).willReturn(1);
        given(policies.sameDayCutoffHour()).willReturn(18);
        given(policies.bookingWindowDays()).willReturn(90);
        given(policies.minRentalDays()).willReturn(1);
        given(policies.maxRentalDays()).willReturn(14);
        given(policies.holdMinutes()).willReturn(15);
        RentalDates dates = new RentalDates(clock, policies);
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation, mock(OrderExtensionRepository.class), policies);
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        OrderService orderService = new OrderService(orderRepository, mock(CartItemRepository.class), storeRepository,
                paymentRepository, availability, dates, policies, expiry, cancellation, mapper,
                mock(CartService.class), mock(VoucherService.class), events, mock(AppNotifier.class), clock);
        StaffOrderService staffOrders = new StaffOrderService(orderRepository, userRepository, orderService, mapper,
                expiry, mock(JobRunner.class), tx, em, clock);
        PickupService pickup = new PickupService(orderRepository, userRepository, staffOrders,
                new ItemLocks(itemRepository, em), dates, events, expiry, tx, clock);
        service = new WalkInService(userRepository, productRepository, itemRepository, availability, dates,
                orderService, staffOrders, pickup, events, expiry, tx);

        TypedQuery<Payment> paymentQuery = mock();
        given(em.createQuery(anyString(), eq(Payment.class))).willReturn(paymentQuery);
        given(paymentQuery.setParameter(anyString(), any())).willReturn(paymentQuery);
        given(paymentQuery.getResultList()).willAnswer(inv -> List.copyOf(payments));
        TypedQuery<OrderEvent> eventQuery = mock();
        given(em.createQuery(anyString(), eq(OrderEvent.class))).willReturn(eventQuery);
        given(eventQuery.setParameter(anyString(), any())).willReturn(eventQuery);
    }

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        vest.setName("Vest nam");
        vest.setSlug("vest-nam");
        vest.setPricePerDay(300_000L);
        vest.setDepositAmount(1_500_000L);
        vest.setStatus(ProductStatus.ACTIVE);
        vest.setRentCount(7);
        given(productRepository.findById(4L)).willReturn(Optional.of(vest));
        for (long id = 13; id <= 15; id++) {
            ProductItem i = new ProductItem();
            i.setId(id);
            i.setCode("VS-" + id);
            i.setProduct(vest);
            i.setSize(ProductSize.M);
            i.setColor("Đen");
            i.setStatus(ProductItemStatus.AVAILABLE);
            items.put(id, i);
            given(itemRepository.findWithLockById(id)).willReturn(Optional.of(i));
        }
        given(itemRepository.findAllById(any())).willAnswer(inv -> StreamSupport
                .stream(inv.<Iterable<Long>>getArgument(0).spliterator(), false)
                .filter(items::containsKey).map(items::get).toList());
        given(availability.pickFreeItems(eq(4L), eq(ProductSize.M), eq("Đen"), any(), any(), anyInt()))
                .willAnswer(inv -> items.values().stream().limit(inv.<Integer>getArgument(5)).toList());
        given(availability.isItemFree(anyLong(), any(), any(), any())).willReturn(true);
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(orderRepository.saveAndFlush(any())).willAnswer(inv -> {
            saved = inv.getArgument(0);
            assertThat(saved.getStatus()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
            saved.setId(123L);
            long n = 501;
            for (var i : saved.getItems()) {
                i.setId(n++);
            }
            return saved;
        });
        given(orderRepository.findWithLockById(123L)).willAnswer(inv -> Optional.of(saved));
        given(paymentRepository.save(any())).willAnswer(inv -> {
            payments.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        User staff = user(STAFF, Role.STAFF, UserStatus.ACTIVE);
        staff.setFullName("Nhân viên A");
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
    }

    private User user(Long id, Role role, UserStatus status) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setStatus(status);
        given(userRepository.findById(id)).willReturn(Optional.of(u));
        return u;
    }

    private static Line line(int quantity, Long... itemIds) {
        return new Line(4L, "M", "Đen", quantity, List.of(itemIds));
    }

    private static WalkInRequest request(LocalDate start, Boolean pickupNow, Boolean identityChecked, Long userId,
            Line... lines) {
        return new WalkInRequest(new Customer(userId, "Nguyễn Văn B", PHONE, null), start, start.plusDays(2),
                List.of(lines), new ConfirmPaymentRequest("BANK_TRANSFER", "FT1", null), pickupNow, identityChecked,
                "Khách quen");
    }

    private StaffOrderDetail create(LocalDate start, Line... lines) {
        return service.create(STAFF, request(start, false, null, null, lines));
    }

    private void assertRejected(WalkInRequest req, String code, String message) {
        assertThatThrownBy(() -> service.create(STAFF, req)).hasFieldOrPropertyWithValue("code", code)
                .hasMessage(message);
        assertThat(payments).isEmpty();
    }

    @Test
    void laterPickup_confirmed_paidInFull_eventsWithStaffName() {
        StaffOrderDetail d = create(TODAY, line(2));

        assertThat(d.status()).isEqualTo(RentalOrderStatus.CONFIRMED);
        assertThat(d.channel()).isEqualTo(OrderChannel.WALK_IN);
        assertThat(d.createdByName()).isEqualTo("Nhân viên A");
        assertThat(d.userId()).isNull();
        assertThat(d.customerPhone()).isEqualTo(PHONE);
        assertThat(d.note()).isEqualTo("Khách quen");
        assertThat(d.rentalFee()).isEqualTo(1_800_000L);
        assertThat(d.totalAmount()).isEqualTo(4_800_000L);
        assertThat(d.holdExpiresAt()).isNull();
        assertThat(d.paidAt()).isEqualTo(NOW);
        assertThat(d.payOnPickup()).isFalse();
        assertThat(payments).singleElement().satisfies(p -> {
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.RENTAL);
            assertThat(p.getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
            assertThat(p.getReference()).isEqualTo("FT1");
            assertThat(p.getAmount()).isEqualTo(4_800_000L);
            assertThat(p.getCreatedBy().getId()).isEqualTo(STAFF);
        });
        assertThat(vest.getRentCount()).isEqualTo(9);
        InOrder calls = inOrder(expiry, orderRepository, events);
        calls.verify(expiry).expireOverdue();
        calls.verify(orderRepository).saveAndFlush(any());
        calls.verify(events).log(123L, OrderEventType.CREATED, "Tạo tại quầy bởi Nhân viên A", STAFF);
        calls.verify(events).log(123L, OrderEventType.PAYMENT_CONFIRMED, "Thu 4.800.000đ chuyển khoản", STAFF);
        verifyNoMoreInteractions(events);
    }

    @Test
    void pickupNow_pickedUp_itemsRented() {
        StaffOrderDetail d = service.create(STAFF, request(TODAY, true, true, null, line(1, 14L)));

        assertThat(d.status()).isEqualTo(RentalOrderStatus.PICKED_UP);
        assertThat(d.pickedUpByName()).isEqualTo("Nhân viên A");
        assertThat(items.get(14L).getStatus()).isEqualTo(ProductItemStatus.RENTED);
        assertThat(items.get(13L).getStatus()).isEqualTo(ProductItemStatus.AVAILABLE);
        verify(events).log(123L, OrderEventType.PICKED_UP, "Giao 1 bộ cho khách", STAFF);
        // Không gọi PickupService.pickup(): expireOverdue chỉ chạy một lần, trước transaction
        verify(expiry).expireOverdue();
    }

    @Test
    void pickupNow_needsIdentityChecked_andStartToday() {
        for (Boolean checked : new Boolean[] {null, false}) {
            assertRejected(request(TODAY, true, checked, null, line(1)), "VALIDATION_ERROR",
                    "Vui lòng kiểm tra giấy tờ của khách");
        }
        assertRejected(request(TODAY.plusDays(1), true, true, null, line(1)), "INVALID_DATES",
                "Chỉ giao đồ ngay được khi ngày nhận là hôm nay");
        assertRejected(request(TODAY.minusDays(1), false, null, null, line(1)), "INVALID_DATES",
                "Ngày nhận sớm nhất là 22/12/2026");
        verifyNoInteractions(orderRepository);
    }

    /** Hai dòng cùng loại, một dòng quét tem đứng sau một dòng tự chọn: không bộ nào bị lấy hai lần. */
    @Test
    void sameVariantLines_neverPickTheSameItem() {
        StaffOrderDetail d = create(TODAY, line(1), line(1), line(1, 13L));

        assertThat(d.items()).extracting(StaffOrderDetail.Item::itemId).containsExactlyInAnyOrder(13L, 14L, 15L);
    }

    @Test
    void notEnoughAcrossLines_409_saysHowManyAreFree() {
        assertRejected(request(TODAY, false, null, null, line(1, 13L), line(3)), "ITEMS_UNAVAILABLE",
                "Vest nam (M, Đen) chỉ còn 3 bộ trống từ 22/12 đến 24/12");
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void itemIds_wrongCount_duplicate_otherVariant_400() {
        assertRejected(request(TODAY, false, null, null, line(2, 13L)), "VALIDATION_ERROR",
                "Số bộ chọn không khớp số lượng");
        assertRejected(request(TODAY, false, null, null, line(2, 13L, 13L)), "VALIDATION_ERROR",
                "Số bộ chọn không khớp số lượng");
        assertRejected(request(TODAY, false, null, null, line(1, 13L), line(1, 13L)), "VALIDATION_ERROR",
                "Một bộ bị chọn ở hai dòng");
        assertRejected(request(TODAY, false, null, null, line(1, 99L)), "VALIDATION_ERROR",
                "Bộ đã chọn không phải Vest nam (M, Đen)");
        items.get(13L).setSize(ProductSize.L);
        assertRejected(request(TODAY, false, null, null, line(1, 13L)), "VALIDATION_ERROR",
                "Bộ đã chọn không phải Vest nam (M, Đen)");
    }

    @Test
    void scannedItem_notReady_orBooked() {
        items.get(13L).setStatus(ProductItemStatus.CLEANING);
        assertRejected(request(TODAY, true, true, null, line(1, 13L)), "ITEM_NOT_READY",
                "Bộ VS-13: Đang giặt. Đổi sang bộ khác trước khi giao");
        assertRejected(request(TODAY, false, null, null, line(1, 13L)), "ITEMS_UNAVAILABLE",
                "Bộ VS-13: Đang giặt, không nhận được hôm nay");
        // Nhận ngày mai thì bộ đang giặt vẫn chọn được, trừ khi đã có lịch
        given(availability.isItemFree(13L, TODAY.plusDays(1), END.plusDays(1), null)).willReturn(false);
        assertRejected(request(TODAY.plusDays(1), false, null, null, line(1, 13L)), "ITEMS_UNAVAILABLE",
                "Bộ VS-13 không còn trống từ 23/12 đến 25/12");
        given(availability.isItemFree(13L, TODAY.plusDays(1), END.plusDays(1), null)).willReturn(true);
        assertThat(create(TODAY.plusDays(1), line(1, 13L)).status()).isEqualTo(RentalOrderStatus.CONFIRMED);
    }

    /** Đơn online vừa giữ bộ cuối cùng giữa lúc chọn bộ và lúc lưu: EXCLUDE ở DB chặn, không thu tiền. */
    @Test
    void onlineOrderTookLastItem_409() {
        willThrow(new DataIntegrityViolationException("could not execute",
                new RuntimeException("violates exclusion constraint \"ex_rental_item_no_overlap\"")))
                .given(orderRepository).saveAndFlush(any());

        assertRejected(request(TODAY, true, true, null, line(1)), "ITEMS_UNAVAILABLE",
                "Đồ vừa có người khác đặt, vui lòng chọn lại");
        verifyNoInteractions(events);
    }

    @Test
    void phoneMatchesExactlyOneActiveCustomer_linked() {
        User one = user(3L, Role.CUSTOMER, UserStatus.ACTIVE);
        User two = user(8L, Role.CUSTOMER, UserStatus.ACTIVE);
        given(userRepository.findByPhoneAndRoleAndStatus(PHONE, Role.CUSTOMER, UserStatus.ACTIVE))
                .willReturn(List.of(one));
        assertThat(create(TODAY, line(1)).userId()).isEqualTo(3L);

        given(userRepository.findByPhoneAndRoleAndStatus(PHONE, Role.CUSTOMER, UserStatus.ACTIVE))
                .willReturn(List.of(one, two));
        assertThat(create(TODAY, line(1)).userId()).isNull();
    }

    @Test
    void userId_mustBeActiveCustomer() {
        user(3L, Role.CUSTOMER, UserStatus.ACTIVE);
        user(5L, Role.CUSTOMER, UserStatus.LOCKED);
        assertThat(service.create(STAFF, request(TODAY, false, null, 3L, line(1))).userId()).isEqualTo(3L);
        payments.clear();
        for (Long id : new Long[] {5L, STAFF, 99L}) {
            assertRejected(request(TODAY, false, null, id, line(1)), "NOT_FOUND", "Không tìm thấy khách hàng");
        }
    }

    @Test
    void hiddenProduct_409_unknownProduct_404() {
        vest.setStatus(ProductStatus.HIDDEN);
        assertRejected(request(TODAY, false, null, null, line(1)), "PRODUCT_UNAVAILABLE",
                "Vest nam tạm ngừng cho thuê");
        assertRejected(request(TODAY, false, null, null, new Line(9L, "M", null, 1, null)), "NOT_FOUND",
                "Không tìm thấy sản phẩm");
    }

    @Test
    void customers_fewerThan4Digits_empty() {
        assertThat(service.customers("")).isEmpty();
        assertThat(service.customers("09-1a")).isEmpty();
        verifyNoInteractions(userRepository);

        service.customers("0912.34");
        verify(userRepository).findTop5ByRoleAndStatusAndPhoneContainingOrderByFullNameAscIdAsc(Role.CUSTOMER,
                UserStatus.ACTIVE, "091234");
    }
}
