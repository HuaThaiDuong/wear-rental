package com.rentwear.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.notification.AppNotifier;
import com.rentwear.payment.PaymentService.VnPayResult;
import com.rentwear.payment.dto.PaymentDto;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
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
import com.rentwear.rental.extension.ExtensionService;
import com.rentwear.rental.extension.ExtensionStatus;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.extension.dto.ExtensionCreated;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.voucher.VoucherService;

/** 8.1, 8.2. Giờ cố định 20:00 VN 17/12 = đúng mẫu ở contract 8.5, nên link tạo ra là link mẫu. */
class PaymentServiceTest {
    static final Instant NOW = Instant.parse("2026-12-17T13:00:00Z");
    static final long TXN_REF = 1797512400000L; // NOW tính bằng mili giây
    static final Long USER = 3L;

    final RentalOrderRepository orderRepository = mock();
    final PaymentRepository paymentRepository = mock();
    final AvailabilityService availability = mock();
    final OrderExpiryService expiry = mock();
    final ExtensionService extensions = mock();
    final Product vest = new Product();
    final PaymentService service;
    final PaymentService unconfigured;
    RentalOrder order;

    PaymentServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        RentalPolicies policies = mock();
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation, mock(OrderExtensionRepository.class), policies);
        OrderService orderService = new OrderService(orderRepository, mock(CartItemRepository.class),
                mock(StoreRepository.class), paymentRepository, availability, new RentalDates(clock, policies),
                policies, expiry, cancellation, mapper, mock(CartService.class), mock(VoucherService.class),
                mock(OrderEventService.class), mock(AppNotifier.class), clock);
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        VnPayProperties props = new VnPayProperties("TESTCODE", VnPaySignerTest.SECRET, VnPaySignerTest.PAY_URL);
        VnPayProperties empty = new VnPayProperties("", "", VnPaySignerTest.PAY_URL);
        service = new PaymentService(orderRepository, paymentRepository, orderService, mapper, expiry, extensions,
                new VnPaySigner(props, "http://localhost:8080"), props, tx, clock);
        unconfigured = new PaymentService(orderRepository, paymentRepository, orderService, mapper, expiry, extensions,
                new VnPaySigner(empty, "http://localhost:8080"), empty, tx, clock);
    }

    /** Đơn 123 của khách 3: 2 bộ vest, 4.800.000đ, giữ đồ tới 20:15. */
    static RentalOrder pendingOrder(Product product) {
        RentalOrder o = new RentalOrder();
        o.setId(123L);
        o.setUserId(USER);
        o.setStore(new Store());
        o.setStatus(RentalOrderStatus.PENDING_PAYMENT);
        o.setStartDate(LocalDate.parse("2026-12-20"));
        o.setEndDate(LocalDate.parse("2026-12-22"));
        o.setRentalDays(3);
        o.setRentalFee(1_800_000L);
        o.setDepositAmount(3_000_000L);
        o.setTotalAmount(4_800_000L);
        o.setHoldExpiresAt(NOW.plusSeconds(15 * 60));
        o.setCreatedAt(NOW);
        for (long n = 0; n < 2; n++) {
            ProductItem pi = new ProductItem();
            pi.setId(13L + n);
            RentalOrderItem i = new RentalOrderItem();
            i.setId(501L + n);
            i.setOrder(o);
            i.setProduct(product);
            i.setProductItem(pi);
            i.setProductName(product.getName());
            i.setSize(ProductSize.M);
            i.setActive(true);
            o.getItems().add(i);
        }
        return o;
    }

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        vest.setName("Vest nam 6 cúc dáng ôm");
        vest.setRentCount(7);
        order = pendingOrder(vest);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        given(paymentRepository.saveAndFlush(any())).willAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void create_newVnPayPayment_signedSampleLink() {
        PaymentDto dto = service.create(USER, 123L, "127.0.0.1");

        verify(expiry).expireOverdue();
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(saved.capture());
        Payment p = saved.getValue();
        assertThat(p.getOrder()).isSameAs(order);
        assertThat(p.getType()).isEqualTo(PaymentType.CHARGE);
        assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.RENTAL);
        assertThat(p.getMethod()).isEqualTo(PaymentMethod.VNPAY);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(p.getAmount()).isEqualTo(4_800_000L);
        assertThat(p.getProviderOrderCode()).isEqualTo(TXN_REF);
        assertThat(p.getDescription()).isEqualTo("RW000123");
        assertThat(p.getExpiresAt()).isEqualTo(order.getHoldExpiresAt());
        assertThat(p.getCreatedAt()).isEqualTo(NOW);

        assertThat(dto.provider()).isEqualTo(PaymentMethod.VNPAY);
        assertThat(dto.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(dto.amount()).isEqualTo(4_800_000L);
        assertThat(dto.description()).isEqualTo("RW000123");
        assertThat(dto.expiresAt()).isEqualTo(Instant.parse("2026-12-17T13:15:00Z"));
        assertThat(dto.sandbox()).isTrue();
        assertThat(dto.checkoutUrl()).startsWith(VnPaySignerTest.PAY_URL + "?vnp_Amount=480000000&")
                .endsWith("&vnp_SecureHash=" + VnPaySignerTest.LINK_HASH);
    }

    @Test
    void create_pendingPaymentStillValid_sameCheckoutUrl_noNewRow() {
        List<Payment> rows = new ArrayList<>();
        given(paymentRepository.saveAndFlush(any())).willAnswer(inv -> {
            rows.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willAnswer(inv -> rows);

        String first = service.create(USER, 123L, "127.0.0.1").checkoutUrl();
        String second = service.create(USER, 123L, "127.0.0.1").checkoutUrl();

        assertThat(second).isEqualTo(first);
        verify(paymentRepository, times(1)).saveAndFlush(any());
    }

    @Test
    void create_pendingPaymentExpiredOrOtherMethod_newRow() {
        Payment old = new Payment();
        old.setMethod(PaymentMethod.VNPAY);
        old.setStatus(PaymentStatus.PENDING);
        old.setExpiresAt(NOW);
        Payment payos = new Payment();
        payos.setMethod(PaymentMethod.PAYOS);
        payos.setStatus(PaymentStatus.PENDING);
        payos.setExpiresAt(NOW.plusSeconds(600));
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(old, payos));

        service.create(USER, 123L, "127.0.0.1");

        verify(paymentRepository).saveAndFlush(any());
    }

    @Test
    void create_duplicateTxnRef_retriesWithPlusOne() {
        List<Long> codes = new ArrayList<>();
        given(paymentRepository.saveAndFlush(any())).willAnswer(inv -> {
            Payment p = inv.getArgument(0);
            codes.add(p.getProviderOrderCode());
            if (codes.size() == 1) {
                throw new DataIntegrityViolationException("could not execute statement", new SQLException(
                        "ERROR: duplicate key value violates unique constraint \"payments_provider_order_code_key\""));
            }
            return p;
        });

        assertThat(service.create(USER, 123L, "127.0.0.1").checkoutUrl()).contains("vnp_TxnRef=" + (TXN_REF + 1));
        assertThat(codes).containsExactly(TXN_REF, TXN_REF + 1);
    }

    @Test
    void create_otherIntegrityError_notRetried() {
        given(paymentRepository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("x",
                new SQLException("ERROR: new row violates check constraint \"payments_method_check\"")));

        assertThatThrownBy(() -> service.create(USER, 123L, "127.0.0.1"))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(paymentRepository, times(1)).saveAndFlush(any());
    }

    @Test
    void create_notConfigured_503() {
        assertThatThrownBy(() -> unconfigured.create(USER, 123L, "127.0.0.1"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.SERVICE_UNAVAILABLE)
                .hasFieldOrPropertyWithValue("code", "PAYMENT_UNAVAILABLE")
                .hasMessage("Cửa hàng chưa bật thanh toán online, vui lòng thanh toán tại cửa hàng");
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_orderNotPendingOrHoldPassed_409() {
        order.setStatus(RentalOrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.create(USER, 123L, "127.0.0.1"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "ORDER_NOT_PAYABLE")
                .hasMessage("Đơn không còn chờ thanh toán");

        order.setStatus(RentalOrderStatus.PENDING_PAYMENT);
        order.setHoldExpiresAt(NOW);
        assertThatThrownBy(() -> service.create(USER, 123L, "127.0.0.1"))
                .hasFieldOrPropertyWithValue("code", "ORDER_NOT_PAYABLE");
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_otherUsersOrder_404() {
        assertThatThrownBy(() -> service.create(99L, 123L, "127.0.0.1"))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    @Test
    void refresh_expiresFirst_returnsOrder() {
        assertThat(service.refresh(USER, 123L).status()).isEqualTo(RentalOrderStatus.PENDING_PAYMENT);
        verify(expiry).expireOverdue();
        assertThatThrownBy(() -> service.refresh(99L, 123L)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    // ---------- Gia hạn (Iter4 5.6, 10.6) ----------

    private static final LocalDate NEW_END = LocalDate.parse("2026-12-24");

    /** Khoản gia hạn 480.000đ (yêu cầu 5 của đơn 123); mỗi lần đọc là một bản mới, như sau khi transaction bị hủy. */
    private List<Payment> extensionPayment(PaymentStatus status, ExtensionStatus extensionStatus) {
        List<Payment> reads = new ArrayList<>();
        given(paymentRepository.findById(9L)).willAnswer(inv -> {
            OrderExtension e = new OrderExtension();
            e.setId(5L);
            e.setOrder(order);
            e.setStatus(extensionStatus);
            Payment p = new Payment();
            p.setId(9L);
            p.setOrder(order);
            p.setExtension(e);
            p.setPurpose(PaymentPurpose.EXTENSION);
            p.setMethod(PaymentMethod.VNPAY);
            p.setStatus(status);
            p.setAmount(4_800_000L);
            reads.add(p);
            return Optional.of(p);
        });
        Optional<Payment> found = paymentRepository.findById(9L);
        given(paymentRepository.findByProviderOrderCode(TXN_REF)).willReturn(found);
        reads.clear();
        order.setStatus(RentalOrderStatus.PICKED_UP);
        return reads;
    }

    private static Map<String, String> signed(String... overrides) {
        Map<String, String> p = new TreeMap<>(VnPaySignerTest.ipnParams());
        for (int i = 0; i < overrides.length; i += 2) {
            p.put(overrides[i], overrides[i + 1]);
        }
        p.put("vnp_SecureHash", VnPaySignerTest.signer(VnPaySignerTest.SECRET).hmac(VnPaySigner.query(p)));
        return p;
    }

    private static DataIntegrityViolationException overlap() {
        return new DataIntegrityViolationException("x", new SQLException(
                "ERROR: conflicting key value violates exclusion constraint \"ex_rental_item_no_overlap\""));
    }

    @Test
    void createExtension_vnPayPayment_ofTheRequest() {
        OrderExtension e = new OrderExtension();
        e.setId(5L);
        e.setOrder(order);
        e.setOldEndDate(order.getEndDate());
        e.setNewEndDate(NEW_END);
        e.setFee(1_200_000L);
        e.setExpiresAt(NOW.plusSeconds(600));
        e.setCreatedAt(NOW);
        given(extensions.request(USER, 123L, NEW_END)).willReturn(e);

        ExtensionCreated created = service.createExtension(USER, 123L, NEW_END, "1.2.3.4, 5.6.7.8", "10.0.0.1");

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue()).satisfies(p -> {
            assertThat(p.getOrder()).isSameAs(order);
            assertThat(p.getExtension()).isSameAs(e);
            assertThat(p.getType()).isEqualTo(PaymentType.CHARGE);
            assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.EXTENSION);
            assertThat(p.getMethod()).isEqualTo(PaymentMethod.VNPAY);
            assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(p.getAmount()).isEqualTo(1_200_000L);
            assertThat(p.getExpiresAt()).isEqualTo(e.getExpiresAt());
        });
        assertThat(created.extension().extraDays()).isEqualTo(2);
        assertThat(created.payment().amount()).isEqualTo(1_200_000L);
        assertThat(created.payment().checkoutUrl()).contains("vnp_Amount=120000000&", "vnp_IpAddr=1.2.3.4&");
        verify(expiry).expireOverdue();
    }

    @Test
    void createExtension_notConfigured_503_beforeAnything() {
        assertThatThrownBy(() -> unconfigured.createExtension(USER, 123L, NEW_END, null, "127.0.0.1"))
                .hasFieldOrPropertyWithValue("code", "PAYMENT_UNAVAILABLE");
        verifyNoInteractions(extensions, expiry);
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void createExtension_duplicateTxnRef_wholeRequestAgain() {
        given(extensions.request(USER, 123L, NEW_END)).willAnswer(inv -> {
            OrderExtension e = new OrderExtension();
            e.setOrder(order);
            e.setOldEndDate(order.getEndDate());
            e.setNewEndDate(NEW_END);
            e.setFee(1L);
            e.setExpiresAt(NOW.plusSeconds(600));
            e.setCreatedAt(NOW);
            return e;
        });
        given(paymentRepository.saveAndFlush(any()))
                .willThrow(new DataIntegrityViolationException("x", new SQLException("payments_provider_order_code_key")))
                .willAnswer(inv -> inv.getArgument(0));

        assertThat(service.createExtension(USER, 123L, NEW_END, null, "::1").payment().checkoutUrl())
                .contains("vnp_TxnRef=" + (TXN_REF + 1));
        verify(extensions, times(2)).request(USER, 123L, NEW_END);
    }

    @Test
    void create_neverReusesExtensionPayment() {
        Payment ext = new Payment();
        ext.setMethod(PaymentMethod.VNPAY);
        ext.setPurpose(PaymentPurpose.EXTENSION);
        ext.setExpiresAt(NOW.plusSeconds(600));
        given(paymentRepository.findByOrderIdAndStatus(123L, PaymentStatus.PENDING)).willReturn(List.of(ext));
        service.create(USER, 123L, "127.0.0.1");
        verify(paymentRepository).saveAndFlush(any());
    }

    @Test
    void extensionPaid_settledOnce_notMarkPaid_lockedBeforeRead() {
        List<Payment> reads = extensionPayment(PaymentStatus.PENDING, ExtensionStatus.EXPIRED);

        assertThat(service.handleVnPay(signed())).isEqualTo(new VnPayResult("00", "Confirm Success", 123L, 5L));

        Payment p = reads.getFirst();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p.getPaidAt()).isEqualTo(NOW);
        assertThat(p.getReference()).isEqualTo("14712345");
        verify(extensions).settle(order, p.getExtension(), p, false);
        InOrder inOrder = inOrder(orderRepository, paymentRepository);
        inOrder.verify(orderRepository).findWithLockById(123L);
        inOrder.verify(paymentRepository).findById(9L);
        // markPaid sẽ ghi khoản trả thừa
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void extensionAlreadyPaid_02() {
        extensionPayment(PaymentStatus.PAID, ExtensionStatus.APPLIED);
        assertThat(service.handleVnPay(signed()))
                .isEqualTo(new VnPayResult("02", "Order already confirmed", 123L, 5L));
        verifyNoInteractions(extensions);
    }

    @Test
    void extensionCancelledOnVnPay_onlyPendingRequestCancelled() {
        for (ExtensionStatus s : List.of(ExtensionStatus.PENDING, ExtensionStatus.EXPIRED)) {
            List<Payment> reads = extensionPayment(PaymentStatus.PENDING, s);
            assertThat(service.handleVnPay(signed("vnp_ResponseCode", "24", "vnp_TransactionStatus", "02")))
                    .isEqualTo(new VnPayResult("00", "Confirm Success", 123L, 5L));
            assertThat(reads.getFirst().getStatus()).isEqualTo(PaymentStatus.CANCELLED);
            assertThat(reads.getFirst().getExtension().getStatus())
                    .isEqualTo(s == ExtensionStatus.PENDING ? ExtensionStatus.CANCELLED : s);
        }
        verifyNoInteractions(extensions);
    }

    @Test
    void extensionLostRace_threeTries_thenGivesUpInNewTransaction() {
        extensionPayment(PaymentStatus.PENDING, ExtensionStatus.PENDING);
        willThrow(overlap()).given(extensions).settle(any(), any(), any(), eq(false));

        assertThat(service.handleVnPay(signed()).code()).isEqualTo("00");

        verify(extensions, times(3)).settle(any(), any(), any(), eq(false));
        verify(extensions).settle(any(), any(), any(), eq(true));
    }

    @Test
    void extensionLostRaceOnce_secondTryWins() {
        extensionPayment(PaymentStatus.PENDING, ExtensionStatus.PENDING);
        willThrow(overlap()).willDoNothing().given(extensions).settle(any(), any(), any(), eq(false));

        assertThat(service.handleVnPay(signed()).code()).isEqualTo("00");

        verify(extensions, times(2)).settle(any(), any(), any(), eq(false));
        verify(extensions, never()).settle(any(), any(), any(), eq(true));
    }

    @Test
    void extensionId_inEveryResultAfterPaymentFound() {
        extensionPayment(PaymentStatus.PENDING, ExtensionStatus.PENDING);
        assertThat(service.handleVnPay(signed("vnp_Amount", "100")))
                .isEqualTo(new VnPayResult("04", "Invalid amount", 123L, 5L));
        willThrow(new IllegalStateException("db down")).given(extensions).settle(any(), any(), any(), anyBoolean());
        assertThat(service.handleVnPay(signed())).isEqualTo(new VnPayResult("99", "Unknown error", 123L, 5L));
        verify(extensions, times(1)).settle(any(), any(), any(), anyBoolean()); // lỗi lạ: để VNPay gọi lại IPN
    }

    @Test
    void return_extension_302ToOrderPage() {
        extensionPayment(PaymentStatus.PENDING, ExtensionStatus.PENDING);
        assertThat(new VnPayController(service, "http://web").returnUrl(signed()).getHeaders().getLocation())
                .hasToString("http://web/account/rentals/123?extension=5");
    }
}
