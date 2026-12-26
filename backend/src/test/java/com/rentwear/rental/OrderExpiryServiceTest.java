package com.rentwear.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.rentwear.config.TimeConfig;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.voucher.VoucherRedemptionRepository;

class OrderExpiryServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");

    private final RentalOrderRepository orderRepository = mock();
    private final OrderEventService events = mock();
    private final VoucherRedemptionRepository redemptions = mock();
    private final OrderExpiryService service = new OrderExpiryService(orderRepository,
            mock(RentalOrderItemRepository.class), mock(PaymentRepository.class), redemptions, events,
            Clock.fixed(NOW, TimeConfig.VIETNAM));

    @Test
    void eachExpiredOrder_getsOneEvent() {
        given(orderRepository.findIdsByStatusAndHoldExpiresAtBefore(RentalOrderStatus.PENDING_PAYMENT, NOW))
                .willReturn(List.of(7L, 9L));

        assertThat(service.expireOverdue()).isEqualTo(2);

        verify(orderRepository).expireByIds(List.of(7L, 9L), NOW);
        verify(redemptions).releaseByOrderIds(List.of(7L, 9L), NOW);
        verify(events).log(eq(7L), eq(OrderEventType.EXPIRED), any(), eq(null));
        verify(events).log(eq(9L), eq(OrderEventType.EXPIRED), any(), eq(null));
        verifyNoMoreInteractions(events);
    }

    @Test
    void nothingExpired_noEvent() {
        assertThat(service.expireOverdue()).isZero();
        verifyNoInteractions(events);
    }
}
