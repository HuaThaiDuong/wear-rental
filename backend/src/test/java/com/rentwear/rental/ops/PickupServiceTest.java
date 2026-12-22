package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.PickupRequest;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;

class PickupServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-24");
    private static final Long STAFF = 2L;
    private static final ConfirmPaymentRequest CASH = new ConfirmPaymentRequest("CASH", null, null);

    private final RentalOrderRepository orderRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final UserRepository userRepository = mock();
    private final StaffOrderService staffOrders = mock();
    private final OrderEventService events = mock();
    private final OrderExpiryService expiry = mock();
    private final EntityManager em = mock();
    private final PickupService service;
    private final RentalOrder order = new RentalOrder();
    private final User staff = new User();
    private ProductItem first;
    private ProductItem second;

    PickupServiceTest() {
        Clock clock = Clock.fixed(NOW, TimeConfig.VIETNAM);
        service = new PickupService(orderRepository, userRepository, staffOrders, new ItemLocks(itemRepository, em),
                new RentalDates(clock, mock(RentalPolicies.class)), events, expiry,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), clock);
    }

    @BeforeEach
    void setUp() {
        order.setId(123L);
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPaidAt(NOW.minusSeconds(3600));
        order.setStartDate(TODAY);
        order.setEndDate(TODAY.plusDays(2));
        order.setTotalAmount(4_800_000L);
        // Dòng 1 giữ bộ id lớn hơn dòng 2
        second = line(14L, "VS-001-DEN-M-02");
        first = line(13L, "VS-001-DEN-M-01");
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
    }

    private ProductItem line(Long itemId, String code) {
        ProductItem i = new ProductItem();
        i.setId(itemId);
        i.setCode(code);
        i.setStatus(ProductItemStatus.AVAILABLE);
        given(itemRepository.findWithLockById(itemId)).willReturn(Optional.of(i));
        RentalOrderItem l = new RentalOrderItem();
        l.setOrder(order);
        l.setProductItem(i);
        order.getItems().add(l);
        return i;
    }

    private void unpaidCod() {
        order.setPayOnPickup(true);
        order.setPaidAt(null);
    }

    private void pickup(ConfirmPaymentRequest payment, String note) {
        service.pickup(123L, STAFF, new PickupRequest(true, payment, note));
    }

    private void assertNotPickedUp(String code, String message) {
        assertThatThrownBy(() -> pickup(null, null)).hasFieldOrPropertyWithValue("code", code).hasMessage(message);
        assertThat(order.getPickedUpAt()).isNull();
        verifyNoInteractions(events, staffOrders);
    }

    @Test
    void paidOrder_itemsRented_pickedUp_paymentIgnored() {
        pickup(CASH, "Khách nhận đủ 2 bộ");

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PICKED_UP);
        assertThat(order.getPickedUpAt()).isEqualTo(NOW);
        assertThat(order.getPickedUpBy()).isSameAs(staff);
        assertThat(first.getStatus()).isEqualTo(ProductItemStatus.RENTED);
        assertThat(second.getStatus()).isEqualTo(ProductItemStatus.RENTED);
        verify(staffOrders, never()).collectPayment(any(), any(), any());
        verify(staffOrders).detail(order);
        verify(events).log(123L, OrderEventType.PICKED_UP, "Giao 2 bộ cho khách. Ghi chú: Khách nhận đủ 2 bộ", STAFF);
    }

    @Test
    void locks_expiryFirst_thenOrder_thenItemsAscending() {
        pickup(null, null);

        InOrder calls = inOrder(expiry, orderRepository, itemRepository);
        calls.verify(expiry).expireOverdue();
        calls.verify(orderRepository).findWithLockById(123L);
        calls.verify(itemRepository).findWithLockById(13L);
        calls.verify(itemRepository).findWithLockById(14L);
    }

    @Test
    void unpaidCod_withoutPayment_409PaymentRequired() {
        unpaidCod();
        assertNotPickedUp("PAYMENT_REQUIRED", "Đơn trả khi nhận đồ: vui lòng thu 4.800.000đ trước khi giao");
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
    }

    @Test
    void unpaidCod_withPayment_collectedInSameRequest() {
        unpaidCod();

        pickup(CASH, null);

        InOrder calls = inOrder(staffOrders, events);
        calls.verify(staffOrders).collectPayment(order, STAFF, CASH);
        calls.verify(events).log(123L, OrderEventType.PICKED_UP, "Giao 2 bộ cho khách", STAFF);
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PICKED_UP);
    }

    @Test
    void itemsNotAvailable_409ListsAll_codMoneyNotCollected() {
        unpaidCod();
        first.setStatus(ProductItemStatus.CLEANING);
        second.setStatus(ProductItemStatus.RENTED);

        assertThatThrownBy(() -> pickup(CASH, null)).hasFieldOrPropertyWithValue("code", "ITEM_NOT_READY")
                .hasMessage("Bộ VS-001-DEN-M-01: Đang giặt, VS-001-DEN-M-02: Đang cho thuê. "
                        + "Đổi sang bộ khác trước khi giao");
        verifyNoInteractions(staffOrders, events);
        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.CONFIRMED);
    }

    /** Bộ đã nạp từ trước còn AVAILABLE, nhưng DB vừa đổi sang giặt: phải xét trạng thái đọc lại sau khi khóa. */
    @Test
    void itemStatusReadAfterLock_notStale() {
        willAnswer(inv -> {
            inv.<ProductItem>getArgument(0).setStatus(ProductItemStatus.CLEANING);
            return null;
        }).given(em).refresh(first);

        assertNotPickedUp("ITEM_NOT_READY", "Bộ VS-001-DEN-M-01: Đang giặt. Đổi sang bộ khác trước khi giao");
    }

    @Test
    void beforeStartDate_afterEndDate_409() {
        order.setStartDate(TODAY.plusDays(1));
        assertNotPickedUp("NOT_PICKUP_DAY", "Đơn nhận từ ngày 25/12/2026");

        order.setStartDate(TODAY.minusDays(3));
        order.setEndDate(TODAY.minusDays(1));
        assertNotPickedUp("NOT_PICKUP_DAY", "Đã quá ngày trả, đơn sẽ được hệ thống hủy");
    }

    @Test
    void lastDay_stillAllowed() {
        order.setStartDate(TODAY.minusDays(2));
        order.setEndDate(TODAY);

        pickup(null, null);

        assertThat(order.getStatus()).isEqualTo(RentalOrderStatus.PICKED_UP);
    }

    @Test
    void notConfirmed_409_unknown_404() {
        order.setStatus(RentalOrderStatus.PICKED_UP);
        assertNotPickedUp("INVALID_ORDER_STATUS", "Chỉ giao được đơn đã xác nhận");
        assertThatThrownBy(() -> service.pickup(9L, STAFF, new PickupRequest(true, null, null)))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }
}
