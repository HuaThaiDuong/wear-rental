package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.ReassignReport;

class ItemReassignServiceTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");
    // PICKED_UP không nằm trong đây: đơn khách đang giữ đồ bị bỏ qua ngay từ câu truy vấn
    private static final Set<RentalOrderStatus> MOVABLE =
            Set.of(RentalOrderStatus.CONFIRMED, RentalOrderStatus.PENDING_PAYMENT);

    private final RentalOrderRepository orderRepository = mock();
    private final RentalOrderItemRepository lineRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final AvailabilityService availability = mock();
    private final RentalDates rentalDates = mock();
    private final OrderEventService events = mock();
    private final ItemReassignService service = new ItemReassignService(orderRepository, lineRepository,
            itemRepository, availability, rentalDates, events);
    private final Product vest = new Product();
    private final ProductItem broken = item(13L, "VS-001-DEN-M-01");

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        given(rentalDates.today()).willReturn(TODAY);
        given(itemRepository.findWithLockById(13L)).willReturn(Optional.of(broken));
    }

    private static ProductItem item(Long id, String code) {
        ProductItem i = new ProductItem();
        i.setId(id);
        i.setCode(code);
        i.setStatus(ProductItemStatus.CLEANING);
        return i;
    }

    private RentalOrderItem line(Long orderId, String start, String end) {
        RentalOrder o = new RentalOrder();
        o.setId(orderId);
        RentalOrderItem l = new RentalOrderItem();
        l.setOrder(o);
        l.setProduct(vest);
        l.setProductItem(broken);
        l.setSize(ProductSize.M);
        l.setColor("Đen");
        l.setStartDate(LocalDate.parse(start));
        l.setEndDate(LocalDate.parse(end));
        return l;
    }

    private void upcoming(List<Long> orderIds, RentalOrderItem... lines) {
        given(lineRepository.findUpcomingOrderIds(13L, TODAY, MOVABLE)).willReturn(orderIds);
        given(lineRepository.findUpcomingLines(13L, TODAY, orderIds, MOVABLE)).willReturn(List.of(lines));
    }

    private void free(RentalOrderItem l, ProductItem... items) {
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", l.getStartDate(), l.getEndDate(), 1))
                .willReturn(List.of(items));
    }

    @Test
    void movesOne_reportsTheOneThatCannotMove() {
        RentalOrderItem first = line(215L, "2026-12-26", "2026-12-27");
        RentalOrderItem second = line(210L, "2026-12-28", "2026-12-30");
        upcoming(List.of(210L, 215L), first, second);
        ProductItem spare = item(14L, "VS-001-DEN-M-02");
        free(first, spare);
        free(second);

        ReassignReport report = service.changeStatusAndReassign(13L, ProductItemStatus.REPAIR, 2L);

        assertThat(broken.getStatus()).isEqualTo(ProductItemStatus.REPAIR);
        assertThat(first.getProductItem()).isSameAs(spare);
        assertThat(second.getProductItem()).isSameAs(broken);
        assertThat(report.moved()).containsExactly(new ReassignReport.Moved(215L, "RW000215",
                LocalDate.parse("2026-12-26"), "VS-001-DEN-M-01", "VS-001-DEN-M-02"));
        String reason = "Không còn bộ M Đen nào trống từ 28/12 đến 30/12";
        assertThat(report.failed()).containsExactly(new ReassignReport.Failed(210L, "RW000210",
                LocalDate.parse("2026-12-28"), "VS-001-DEN-M-01", reason));
        verify(events).log(215L, OrderEventType.ITEM_SWAPPED, "Đổi VS-001-DEN-M-01 → VS-001-DEN-M-02", 2L);
        verify(events).log(210L, OrderEventType.REASSIGN_FAILED, "Chưa đổi được VS-001-DEN-M-01: " + reason, 2L);
    }

    @Test
    void locksOrdersAscendingThenItem_andWritesStatusBeforePicking() {
        RentalOrderItem l = line(215L, "2026-12-26", "2026-12-27");
        upcoming(List.of(210L, 215L), l);
        free(l, item(14L, "VS-001-DEN-M-02"));

        service.changeStatusAndReassign(13L, ProductItemStatus.RETIRED, 2L);

        InOrder calls = inOrder(orderRepository, itemRepository, lineRepository, availability);
        calls.verify(lineRepository).findUpcomingOrderIds(13L, TODAY, MOVABLE);
        calls.verify(orderRepository).findWithLockById(210L);
        calls.verify(orderRepository).findWithLockById(215L);
        calls.verify(itemRepository).findWithLockById(13L);
        calls.verify(itemRepository).saveAndFlush(broken);
        calls.verify(lineRepository).findUpcomingLines(13L, TODAY, List.of(210L, 215L), MOVABLE);
        calls.verify(availability).pickFreeItems(any(), any(), any(), any(), any(), anyInt());
        calls.verify(lineRepository).flush();
    }

    @Test
    void noUpcomingOrder_onlyChangesStatus() {
        upcoming(List.of());

        ReassignReport report = service.changeStatusAndReassign(13L, ProductItemStatus.RETIRED, 2L);

        assertThat(broken.getStatus()).isEqualTo(ProductItemStatus.RETIRED);
        assertThat(report.moved()).isEmpty();
        assertThat(report.failed()).isEmpty();
        verifyNoInteractions(orderRepository, availability, events);
        verify(lineRepository, never()).findUpcomingLines(any(), any(), any(), any());
    }

    @Test
    void replacementTakenMeanwhile_409_noMoreSql() {
        RentalOrderItem l = line(215L, "2026-12-26", "2026-12-27");
        upcoming(List.of(215L), l);
        free(l, item(14L, "VS-001-DEN-M-02"));
        willThrow(new DataIntegrityViolationException("violates exclusion constraint \"ex_rental_item_no_overlap\""))
                .given(lineRepository).flush();

        assertThatThrownBy(() -> service.changeStatusAndReassign(13L, ProductItemStatus.REPAIR, 2L))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasFieldOrPropertyWithValue("code", "SWAP_UNAVAILABLE")
                .hasMessage("Bộ thay thế vừa có người đặt, vui lòng thử lại");
        verifyNoInteractions(events);
    }

    @Test
    void unknownItem_404() {
        assertThatThrownBy(() -> service.changeStatusAndReassign(99L, ProductItemStatus.REPAIR, 2L))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }
}
