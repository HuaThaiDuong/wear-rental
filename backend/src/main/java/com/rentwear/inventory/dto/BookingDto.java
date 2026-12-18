package com.rentwear.inventory.dto;

import java.time.LocalDate;

import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;

public record BookingDto(Long orderId, String orderCode, RentalOrderStatus orderStatus,
        LocalDate startDate, LocalDate endDate) {

    public static BookingDto from(RentalOrderItem i) {
        RentalOrder o = i.getOrder();
        return new BookingDto(o.getId(), OrderCodes.format(o.getId()), o.getStatus(), i.getStartDate(), i.getEndDate());
    }
}
