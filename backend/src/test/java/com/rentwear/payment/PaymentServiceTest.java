package com.rentwear.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.notification.AppNotifier;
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
    final Product vest = new Product();
    final PaymentService service;
    final PaymentService unconfigured;
    RentalOrder order;

    PaymentServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        RentalPolicies policies = mock();
        CancellationPolicy cancellation = new CancellationPolicy(policies);
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                cancellation);
        OrderService orderService = new OrderService(orderRepository, mock(CartItemRepository.class),
                mock(StoreRepository.class), paymentRepository, availability, new RentalDates(clock, policies),
                policies, expiry, cancellation, mapper, mock(CartService.class), mock(VoucherService.class),
                mock(OrderEventService.class), mock(AppNotifier.class), clock);
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        VnPayProperties props = new VnPayProperties("TESTCODE", VnPaySignerTest.SECRET, VnPaySignerTest.PAY_URL);
        VnPayProperties empty = new VnPayProperties("", "", VnPaySignerTest.PAY_URL);
        service = new PaymentService(orderRepository, paymentRepository, orderService, mapper, expiry,
                new VnPaySigner(props, "http://localhost:8080"), props, tx, clock);
        unconfigured = new PaymentService(orderRepository, paymentRepository, orderService, mapper, expiry,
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
}
