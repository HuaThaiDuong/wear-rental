package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.rentwear.config.TimeConfig;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.OrderSettlementService.SettleNow;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

class OrderSettlementServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-25T03:00:00Z");
    private static final Long STAFF = 2L;

    private final RentalOrderRepository orderRepository = mock();
    private final PaymentRepository paymentRepository = mock();
    private final UserRepository userRepository = mock();
    private final OrderEventService events = mock();
    private final OrderSettlementService service = new OrderSettlementService(orderRepository, paymentRepository,
            userRepository, events, Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final User staff = new User();
    private final RentalOrder order = new RentalOrder();

    @BeforeEach
    void setUp() {
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
        order.setId(123L);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        order.setDepositAmount(3_000_000L);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
    }

    private void line(Long lateFee, Long damageFee) {
        RentalOrderItem i = new RentalOrderItem();
        i.setLateFee(lateFee);
        i.setDamageFee(damageFee);
        order.getItems().add(i);
    }

    private Payment onlyPayment() {
        ArgumentCaptor<Payment> saved = ArgumentCaptor.captor();
        verify(paymentRepository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void feesBelowDeposit_pendingRefund_returned() {
        line(150_000L, 0L); // lần trả trước
        line(150_000L, 300_000L);

        service.settle(order, STAFF, null);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.RETURNED);
        assertThat(order.getReturnedAt()).isEqualTo(NOW);
        assertThat(order.getCompletedAt()).isNull();
        assertThat(order.getLateFee()).isEqualTo(300_000);
        assertThat(order.getDamageFee()).isEqualTo(300_000);
        assertThat(order.getDepositRefund()).isEqualTo(2_400_000);
        assertThat(order.getExtraCharge()).isZero();
        Payment p = onlyPayment();
        assertThat(p.getOrder()).isSameAs(order);
        assertThat(p.getType()).isEqualTo(PaymentType.REFUND);
        assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.DEPOSIT_REFUND);
        assertThat(p.getMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(p.getAmount()).isEqualTo(2_400_000);
        assertThat(p.getProcessedBy()).isNull();
        verify(events).log(123L, OrderEventType.RETURNED,
                "Đã trả đủ đồ: phí trễ 300.000đ, phí hư hỏng 300.000đ, hoàn cọc 2.400.000đ", STAFF);
        verify(events, never()).log(any(), eq(OrderEventType.COMPLETED), any(), any());
    }

    @Test
    void feesAboveDeposit_pendingExtraFee() {
        line(500_000L, 3_000_000L);

        service.settle(order, STAFF, null);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.RETURNED);
        assertThat(order.getDepositRefund()).isZero();
        assertThat(order.getExtraCharge()).isEqualTo(500_000);
        Payment p = onlyPayment();
        assertThat(p.getType()).isEqualTo(PaymentType.CHARGE);
        assertThat(p.getPurpose()).isEqualTo(PaymentPurpose.EXTRA_FEE);
        assertThat(p.getMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(p.getAmount()).isEqualTo(500_000);
    }

    @Test
    void feesEqualDeposit_noPayment_completedAtOnce() {
        line(0L, 3_000_000L);

        service.settle(order, STAFF, null);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.COMPLETED);
        assertThat(order.getCompletedAt()).isEqualTo(NOW);
        verify(paymentRepository, never()).save(any());
        verify(events).log(eq(123L), eq(OrderEventType.COMPLETED), any(), eq(STAFF));
    }

    @Test
    void settleNow_paidAtCounter_completed() {
        line(null, null);

        service.settle(order, STAFF, new SettleNow(PaymentMethod.CASH, "PC-01"));

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.COMPLETED);
        Payment p = onlyPayment();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p.getPaidAt()).isEqualTo(NOW);
        assertThat(p.getMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(p.getReference()).isEqualTo("PC-01");
        assertThat(p.getProcessedBy()).isSameAs(staff);
        assertThat(p.getAmount()).isEqualTo(3_000_000);
        verify(events).log(123L, OrderEventType.REFUND_PROCESSED, "Hoàn cọc 3.000.000đ ngay tại quầy", STAFF);
    }

    @Test
    void tryComplete_onlyWhenReturnedAndNothingPending() {
        List<PaymentPurpose> settlement = List.of(PaymentPurpose.DEPOSIT_REFUND, PaymentPurpose.EXTRA_FEE);
        assertThat(service.tryComplete(123L, STAFF)).isFalse(); // còn PICKED_UP

        order.setStatus(RentalOrderStatus.RETURNED);
        given(paymentRepository.existsByOrderIdAndStatusAndPurposeIn(123L, PaymentStatus.PENDING, settlement))
                .willReturn(true);
        assertThat(service.tryComplete(123L, STAFF)).isFalse();
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.RETURNED);

        given(paymentRepository.existsByOrderIdAndStatusAndPurposeIn(123L, PaymentStatus.PENDING, settlement))
                .willReturn(false);
        assertThat(service.tryComplete(123L, STAFF)).isTrue();
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.COMPLETED);
        assertThat(service.tryComplete(123L, STAFF)).isFalse(); // gọi lại không ghi thêm gì
        verify(events).log(eq(123L), eq(OrderEventType.COMPLETED), any(), eq(STAFF));
    }
}
