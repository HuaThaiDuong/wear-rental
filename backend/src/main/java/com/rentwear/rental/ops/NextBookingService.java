package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrderItemRepository;

import lombok.RequiredArgsConstructor;

/** Lịch giữ kế tiếp của một bộ đồ: hạn giặt/sửa của phiếu bảo trì. */
@Service
@RequiredArgsConstructor
public class NextBookingService {

    private final RentalOrderItemRepository rentalOrderItemRepository;

    public record NextBooking(LocalDate startDate, Long orderId, String orderCode) {
    }

    /** Dòng đang giữ lịch có ngày nhận sớm nhất từ fromInclusive trở đi. */
    public Optional<NextBooking> nextBooking(Long itemId, LocalDate fromInclusive) {
        return rentalOrderItemRepository
                .findFirstByProductItemIdAndActiveTrueAndStartDateGreaterThanEqualOrderByStartDateAsc(itemId,
                        fromInclusive)
                .map(i -> new NextBooking(i.getStartDate(), i.getOrder().getId(),
                        OrderCodes.format(i.getOrder().getId())));
    }
}
