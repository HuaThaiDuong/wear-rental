package com.rentwear.payment.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.payment.admin.dto.PaymentSummary;
import com.rentwear.payment.admin.dto.PaymentSummary.Group;
import com.rentwear.payment.admin.dto.ProcessPaymentRequest;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.OrderSettlementService;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;

// Bộ lọc và summary chạy bằng SQL, test này không kiểm. Đơn chuyển COMPLETED thật: RentalLifecycleIntegrationTest
@WebMvcTest(value = AdminPaymentController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AdminPaymentServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-23T03:00:00Z");
    private static final Long ADMIN = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AdminPaymentService mockService;

    private final AdminPaymentRepository repository = mock();
    private final RentalOrderRepository orderRepository = mock();
    private final UserRepository userRepository = mock();
    private final StaffOrderService staffOrders = mock();
    private final OrderSettlementService settlement = mock();
    private final OrderEventService events = mock();
    private final AdminPaymentService service = new AdminPaymentService(repository, orderRepository, userRepository,
            staffOrders, settlement, events, mock(OrderExpiryService.class),
            new TransactionTemplate(mock(PlatformTransactionManager.class)), mock(EntityManager.class),
            Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final RentalOrder order = new RentalOrder();
    private final Payment payment = new Payment();

    @BeforeEach
    void setUp() {
        User admin = new User();
        admin.setId(ADMIN);
        admin.setFullName("Quản trị RentWear");
        given(userRepository.getReferenceById(ADMIN)).willReturn(admin);
        order.setId(123L);
        payment.setId(77L);
        payment.setOrder(order);
        payment.setAmount(2_400_000L);
        given(repository.findOrderId(77L)).willReturn(Optional.of(123L));
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(repository.findWithLockById(77L)).willReturn(Optional.of(payment));
    }

    private void is(PaymentType type, PaymentPurpose purpose, PaymentMethod method, PaymentStatus status) {
        payment.setType(type);
        payment.setPurpose(purpose);
        payment.setMethod(method);
        payment.setStatus(status);
    }

    private static ProcessPaymentRequest req(String method, String reference, String note) {
        return new ProcessPaymentRequest(method, reference, note);
    }

    @Test
    void depositRefund_paid_locksOrderFirst_thenTryComplete() {
        is(PaymentType.REFUND, PaymentPurpose.DEPOSIT_REFUND, PaymentMethod.BANK_TRANSFER, PaymentStatus.PENDING);

        var row = service.process(77L, ADMIN, req("CASH", " FT2535 ", null));

        assertThat(row.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(row.method()).isEqualTo(PaymentMethod.CASH);
        assertThat(row.reference()).isEqualTo("FT2535");
        assertThat(row.paidAt()).isEqualTo(NOW);
        assertThat(row.processedByName()).isEqualTo("Quản trị RentWear");
        assertThat(row.orderCode()).isEqualTo("RW000123");
        var steps = inOrder(orderRepository, repository, events, settlement);
        steps.verify(orderRepository).findWithLockById(123L);
        steps.verify(repository).findWithLockById(77L);
        steps.verify(events).log(123L, OrderEventType.REFUND_PROCESSED, "Hoàn cọc 2.400.000đ tiền mặt", ADMIN);
        steps.verify(settlement).tryComplete(123L, ADMIN);
        verifyNoInteractions(staffOrders);
    }

    @Test
    void extraFee_logsCollected() {
        is(PaymentType.CHARGE, PaymentPurpose.EXTRA_FEE, PaymentMethod.CASH, PaymentStatus.PENDING);
        service.process(77L, ADMIN, req("BANK_TRANSFER", null, null));
        verify(events).log(123L, OrderEventType.EXTRA_FEE_COLLECTED, "Thu thêm 2.400.000đ chuyển khoản", ADMIN);
        verify(settlement).tryComplete(123L, ADMIN);
    }

    @Test
    void emptyNote_keepsSystemNote_newNoteReplaces() {
        is(PaymentType.REFUND, PaymentPurpose.OVERPAY_REFUND, PaymentMethod.BANK_TRANSFER, PaymentStatus.PENDING);
        payment.setNote("Khách thanh toán VNPay khi đơn đã hủy");
        assertThat(service.process(77L, ADMIN, req("BANK_TRANSFER", null, " ")).note())
                .isEqualTo("Khách thanh toán VNPay khi đơn đã hủy");
        payment.setStatus(PaymentStatus.PENDING);
        assertThat(service.process(77L, ADMIN, req("BANK_TRANSFER", null, "Đã gọi khách")).note())
                .isEqualTo("Đã gọi khách");
    }

    @Test
    void codRental_collectedLikeStaff() {
        is(PaymentType.CHARGE, PaymentPurpose.RENTAL, PaymentMethod.CASH, PaymentStatus.PENDING);
        service.process(77L, ADMIN, req("CASH", null, "Thu ở quầy"));
        verify(staffOrders).collectPayment(order, ADMIN, new ConfirmPaymentRequest("CASH", null, "Thu ở quầy"));
        assertThat(payment.getProcessedBy().getId()).isEqualTo(ADMIN);
        verifyNoInteractions(events); // collectPayment tự ghi PAYMENT_CONFIRMED
    }

    @Test
    void notPending_orOnlinePayment_is409_nothingChanged() {
        for (PaymentStatus s : List.of(PaymentStatus.PAID, PaymentStatus.CANCELLED, PaymentStatus.EXPIRED)) {
            is(PaymentType.REFUND, PaymentPurpose.DEPOSIT_REFUND, PaymentMethod.BANK_TRANSFER, s);
            assertCode("PAYMENT_NOT_PROCESSABLE", 77L);
            assertThat(payment.getStatus()).isEqualTo(s);
        }
        for (PaymentMethod m : List.of(PaymentMethod.VNPAY, PaymentMethod.PAYOS)) {
            is(PaymentType.CHARGE, PaymentPurpose.RENTAL, m, PaymentStatus.PENDING);
            assertCode("PAYMENT_NOT_PROCESSABLE", 77L);
        }
        assertCode("NOT_FOUND", 99L);
        assertThat(payment.getProcessedBy()).isNull();
        verify(settlement, never()).tryComplete(anyLong(), anyLong());
        verifyNoInteractions(events, staffOrders);
    }

    private void assertCode(String code, Long id) {
        assertThatThrownBy(() -> service.process(id, ADMIN, req("CASH", null, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    @Test
    void summary_groupsByTypeAndStatus_ignoresCancelledAndExpired() {
        assertThat(PaymentSummary.of(List.of(
                new Group(PaymentType.CHARGE, PaymentStatus.PAID, 9_600_000L, 3L),
                new Group(PaymentType.REFUND, PaymentStatus.PAID, 4_800_000L, 1L),
                new Group(PaymentType.REFUND, PaymentStatus.PENDING, 2_400_000L, 2L),
                new Group(PaymentType.CHARGE, PaymentStatus.EXPIRED, 700_000L, 1L),
                new Group(PaymentType.CHARGE, PaymentStatus.CANCELLED, 900_000L, 1L))))
                .isEqualTo(new PaymentSummary(9_600_000, 4_800_000, 4_800_000, 2_400_000, 2, 0, 0));
    }

    @Test
    void badListParams_are400() {
        LocalDate d = LocalDate.parse("2026-12-01");
        List<Runnable> calls = List.of(
                () -> service.list(null, null, null, null, d, d.minusDays(1), null, 1, 20),
                () -> service.list(null, null, null, null, null, null, null, 0, 20),
                () -> service.list(null, null, null, null, null, null, null, 1, 101));
        calls.forEach(c -> assertThatThrownBy(c::run).isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("BAD_REQUEST"));
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject(ADMIN.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void onlyAdmin_paramsParsed_methodValidated() throws Exception {
        mockMvc.perform(get("/api/admin/payments")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/payments").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/payments?type=REFUND&method=&status=PENDING&purpose=DEPOSIT_REFUND"
                + "&from=2026-12-01&to=2026-12-31&q=rw123").with(as("ADMIN"))).andExpect(status().isOk());
        verify(mockService).list(PaymentType.REFUND, null, PaymentStatus.PENDING, PaymentPurpose.DEPOSIT_REFUND,
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), "rw123", 1, 20);
        mockMvc.perform(post("/api/admin/payments/77/process").with(as("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"VNPAY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("method: Hình thức thanh toán không hợp lệ"));
        verify(mockService, never()).process(any(), any(), any());
    }
}
