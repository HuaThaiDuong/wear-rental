package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.ops.NextBookingService.NextBooking;

class NextBookingServiceTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");

    private final RentalOrderItemRepository repository = mock();
    private final NextBookingService service = new NextBookingService(repository);

    @Test
    void nextBooking_dateAndOrderCode() {
        RentalOrder order = new RentalOrder();
        order.setId(210L);
        RentalOrderItem line = new RentalOrderItem();
        line.setOrder(order);
        line.setStartDate(LocalDate.parse("2026-12-26"));
        given(repository.findFirstByProductItemIdAndActiveTrueAndStartDateGreaterThanEqualOrderByStartDateAsc(13L,
                TODAY)).willReturn(Optional.of(line));

        assertThat(service.nextBooking(13L, TODAY))
                .contains(new NextBooking(LocalDate.parse("2026-12-26"), 210L, "RW000210"));
    }

    @Test
    void noUpcomingBooking_empty() {
        assertThat(service.nextBooking(13L, TODAY)).isEmpty();
    }
}
