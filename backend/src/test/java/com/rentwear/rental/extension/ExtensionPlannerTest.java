package com.rentwear.rental.extension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.extension.ExtensionPlanner.Swap;

/** Đơn X (100) giữ bộ A (13) tới 25/12, gia hạn tới 28/12. Đơn sau cùng sản phẩm 4, size M, màu Đen. */
class ExtensionPlannerTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-24");
    private static final LocalDate NEW_END = LocalDate.parse("2026-12-28");

    private final RentalOrderItemRepository lineRepository = mock();
    private final AvailabilityService availability = mock();
    private final RentalDates rentalDates = mock();
    private final ExtensionPlanner planner = new ExtensionPlanner(lineRepository, availability, rentalDates);
    private final Product vest = new Product();
    private final ProductItem a = item(13L, ProductItemStatus.RENTED);
    private final ProductItem b = item(14L, ProductItemStatus.CLEANING);
    private final ProductItem c = item(15L, ProductItemStatus.AVAILABLE);
    private final RentalOrder x = order(100L, RentalOrderStatus.PICKED_UP);

    @BeforeEach
    void setUp() {
        vest.setId(4L);
        given(rentalDates.today()).willReturn(TODAY);
        line(1L, x, a, "2026-12-23", "2026-12-25");
    }

    private static ProductItem item(Long id, ProductItemStatus status) {
        ProductItem i = new ProductItem();
        i.setId(id);
        i.setStatus(status);
        return i;
    }

    private static RentalOrder order(Long id, RentalOrderStatus status) {
        RentalOrder o = new RentalOrder();
        o.setId(id);
        o.setStatus(status);
        return o;
    }

    private RentalOrderItem line(Long id, RentalOrder o, ProductItem item, String start, String end) {
        RentalOrderItem l = new RentalOrderItem();
        l.setId(id);
        l.setOrder(o);
        l.setProduct(vest);
        l.setProductItem(item);
        l.setSize(ProductSize.M);
        l.setColor("Đen");
        l.setStartDate(LocalDate.parse(start));
        l.setEndDate(LocalDate.parse(end));
        o.getItems().add(l);
        return l;
    }

    private void blocking(RentalOrderItem... lines) {
        List<Long> ids = Arrays.stream(lines).map(RentalOrderItem::getId).toList();
        given(lineRepository.findExtensionBlockingLineIds(100L, NEW_END)).willReturn(ids);
        given(lineRepository.findByIdInOrderByOrderIdAscIdAsc(ids)).willReturn(List.of(lines));
    }

    private void free(ProductItem... items) {
        given(availability.pickFreeItems(any(), any(), any(), any(), any(), anyInt())).willReturn(List.of(items));
    }

    @Test
    void nobodyBlocking_emptyPlan() {
        assertThat(planner.plan(x, NEW_END)).contains(List.of());
        verifyNoInteractions(availability);
    }

    @Test
    void laterOrder_movesToFreeItem_askedWithItsOwnDates() {
        RentalOrderItem y = line(2L, order(101L, RentalOrderStatus.CONFIRMED), a, "2026-12-26", "2026-12-27");
        blocking(y);
        given(availability.pickFreeItems(4L, ProductSize.M, "Đen", y.getStartDate(), y.getEndDate(), Integer.MAX_VALUE))
                .willReturn(List.of(b));

        assertThat(planner.plan(x, NEW_END)).contains(List.of(new Swap(y, b)));
    }

    @Test
    void replacementNeverAnotherItemOfTheExtendingOrder() {
        line(3L, x, b, "2026-12-23", "2026-12-25"); // X giữ cả A và B
        RentalOrderItem y = line(2L, order(101L, RentalOrderStatus.CONFIRMED), a, "2026-12-26", "2026-12-27");
        blocking(y);

        free(b);
        assertThat(planner.plan(x, NEW_END)).isEmpty();
        free(b, c);
        assertThat(planner.plan(x, NEW_END)).contains(List.of(new Swap(y, c)));
    }

    @Test
    void twoLaterOrders_sameDays_neverSameItem_differentDaysMay() {
        RentalOrderItem y = line(2L, order(101L, RentalOrderStatus.CONFIRMED), a, "2026-12-26", "2026-12-27");
        RentalOrderItem sameDays = line(3L, order(102L, RentalOrderStatus.PENDING_PAYMENT), a, "2026-12-27", "2026-12-29");
        blocking(y, sameDays);
        free(b);
        assertThat(planner.plan(x, NEW_END)).isEmpty();
        free(b, c);
        assertThat(planner.plan(x, NEW_END)).contains(List.of(new Swap(y, b), new Swap(sameDays, c)));

        RentalOrderItem after = line(4L, order(103L, RentalOrderStatus.CONFIRMED), a, "2026-12-28", "2026-12-29");
        blocking(y, after);
        free(b);
        assertThat(planner.plan(x, NEW_END)).contains(List.of(new Swap(y, b), new Swap(after, b)));
    }

    @Test
    void laterOrderNotMovable_cannotExtend() {
        for (RentalOrderStatus s : RentalOrderStatus.values()) {
            blocking(line(2L, order(101L, s), a, "2026-12-26", "2026-12-27"));
            free(b);
            assertThat(planner.plan(x, NEW_END).isPresent()).as(s.name())
                    .isEqualTo(s == RentalOrderStatus.CONFIRMED || s == RentalOrderStatus.PENDING_PAYMENT);
        }
    }

    @Test
    void laterOrderStartsTodayOrEarlier_onlyAvailableItem() {
        for (String start : List.of("2026-12-23", "2026-12-24")) {
            RentalOrderItem y = line(2L, order(101L, RentalOrderStatus.CONFIRMED), a, start, "2026-12-27");
            blocking(y);
            free(b);
            assertThat(planner.plan(x, NEW_END)).isEqualTo(Optional.empty());
            free(b, c);
            assertThat(planner.plan(x, NEW_END)).contains(List.of(new Swap(y, c)));
        }
    }
}
