package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.SwapOption;
import com.rentwear.rental.staff.StaffOrderService;

import jakarta.persistence.EntityManager;

class SwapServiceTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-24");
    private static final Long STAFF = 2L;

    private final RentalOrderRepository orderRepository = mock();
    private final RentalOrderItemRepository lineRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final StaffOrderService staffOrders = mock();
    private final AvailabilityService availability = mock();
    private final RentalDates rentalDates = mock();
    private final OrderEventService events = mock();
    private final EntityManager em = mock();
    private final SwapService service = new SwapService(orderRepository, lineRepository, staffOrders, availability,
            new ItemLocks(itemRepository, em), rentalDates, events, mock(OrderExpiryService.class),
            new TransactionTemplate(mock(PlatformTransactionManager.class)));
    private final RentalOrder order = new RentalOrder();
    private final RentalOrderItem line = new RentalOrderItem();
    private final ProductItem current = item(13L, "VS-01", ProductItemStatus.CLEANING);
    private final ProductItem ready = item(14L, "VS-02", ProductItemStatus.AVAILABLE);
    private final ProductItem cleaning = item(15L, "VS-03", ProductItemStatus.CLEANING);

    @BeforeEach
    void setUp() {
        Product vest = new Product();
        vest.setId(4L);
        order.setId(123L);
        order.setStatus(RentalOrderStatus.CONFIRMED);
        line.setId(501L);
        line.setOrder(order);
        line.setProduct(vest);
        line.setProductItem(current);
        line.setSize(ProductSize.M);
        line.setColor("Đen");
        order.getItems().add(line);
        starting(TODAY.plusDays(2));
        given(rentalDates.today()).willReturn(TODAY);
        given(orderRepository.findWithLockById(123L)).willReturn(Optional.of(order));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        given(availability.isItemFree(anyLong(), any(), any(), any())).willReturn(true);
    }

    private ProductItem item(Long id, String code, ProductItemStatus status) {
        ProductItem i = new ProductItem();
        i.setId(id);
        i.setCode(code);
        i.setStatus(status);
        given(itemRepository.findWithLockById(id)).willReturn(Optional.of(i));
        return i;
    }

    private void starting(LocalDate start) {
        line.setStartDate(start);
        line.setEndDate(start.plusDays(1));
        // Như pickFreeItems thật với ngày khác hôm nay: AVAILABLE trước, có cả bộ đang giặt
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", start, start.plusDays(1), Integer.MAX_VALUE))
                .willReturn(List.of(ready, current, cleaning));
    }

    private void assertUnavailable(Long itemId) {
        assertThatThrownBy(() -> service.swap(123L, 501L, STAFF, itemId))
                .hasFieldOrPropertyWithValue("code", "SWAP_UNAVAILABLE");
        verifyNoInteractions(events, staffOrders);
    }

    @Test
    void options_futureOrder_includesCleaning_excludesCurrent() {
        assertThat(service.options(123L, 501L)).containsExactly(
                new SwapOption(14L, "VS-02", ProductItemStatus.AVAILABLE),
                new SwapOption(15L, "VS-03", ProductItemStatus.CLEANING));
    }

    /** Ngày nhận trước hôm nay: pickFreeItems không tự giới hạn AVAILABLE. */
    @Test
    void latePickup_onlyAvailable_optionsAndSwapAgree() {
        starting(TODAY.minusDays(1));

        assertThat(service.options(123L, 501L)).extracting(SwapOption::itemId).containsExactly(14L);
        assertUnavailable(15L);
    }

    @Test
    void swap_noItemId_picksFirst_logsEvent() {
        service.swap(123L, 501L, STAFF, null);

        assertThat(line.getProductItem()).isSameAs(ready);
        verify(lineRepository).saveAndFlush(line);
        verify(events).log(123L, OrderEventType.ITEM_SWAPPED, "Đổi VS-01 → VS-02", STAFF);
        verify(staffOrders).detail(order);
    }

    @Test
    void swap_chosenItem() {
        service.swap(123L, 501L, STAFF, 15L);

        assertThat(line.getProductItem()).isSameAs(cleaning);
    }

    @Test
    void swap_itemNotInOptions_orSameItem_409() {
        assertUnavailable(99L);
        assertUnavailable(13L);
        assertThat(line.getProductItem()).isSameAs(current);
        verify(itemRepository, never()).findWithLockById(anyLong());
    }

    @Test
    void swap_nothingFree_409SaysWhichVariant() {
        given(availability.pickFreeItems(any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .willReturn(List.of(current));

        assertThatThrownBy(() -> service.swap(123L, 501L, STAFF, null))
                .hasFieldOrPropertyWithValue("code", "SWAP_UNAVAILABLE")
                .hasMessage("Không còn bộ M Đen nào trống từ 26/12 đến 27/12");
    }

    @Test
    void swap_statusChangedBeforeLock_409() {
        starting(TODAY);
        willAnswer(inv -> {
            ready.setStatus(ProductItemStatus.CLEANING);
            return null;
        }).given(em).refresh(ready);

        assertUnavailable(14L);
        assertThat(line.getProductItem()).isSameAs(current);
    }

    @Test
    void swap_overlapConstraint_409_noMoreSql() {
        given(lineRepository.saveAndFlush(line)).willThrow(
                new DataIntegrityViolationException("violates exclusion constraint \"ex_rental_item_no_overlap\""));

        assertUnavailable(14L);
    }

    @Test
    void swap_deadlock_409_noMoreSql() {
        given(lineRepository.saveAndFlush(line)).willThrow(new CannotAcquireLockException("deadlock detected"));

        assertUnavailable(14L);
    }

    @Test
    void wrongStatus_returnedLine_unknownLine() {
        assertThatThrownBy(() -> service.swap(123L, 9L, STAFF, null)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        order.setStatus(RentalOrderStatus.PICKED_UP);
        assertThatThrownBy(() -> service.options(123L, 501L)).hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        line.setReturnedAt(Instant.now());
        assertThatThrownBy(() -> service.swap(123L, 501L, STAFF, null))
                .hasFieldOrPropertyWithValue("code", "ALREADY_RETURNED");
    }
}
