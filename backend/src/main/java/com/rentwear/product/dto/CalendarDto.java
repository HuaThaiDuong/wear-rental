package com.rentwear.product.dto;

import java.time.LocalDate;
import java.util.List;

import com.rentwear.product.ProductSize;
import com.rentwear.rental.DayFree;

/** GET /api/products/{slug}/calendar (contract iter2 5.2). */
public record CalendarDto(ProductSize size, String color, int totalItems,
        LocalDate firstStartDate, LocalDate lastStartDate, int minDays, int maxDays, List<DayFree> days) {
}
