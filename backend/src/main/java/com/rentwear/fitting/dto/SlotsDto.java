package com.rentwear.fitting.dto;

import java.time.LocalDate;
import java.util.List;

/** Khung giờ của một ngày. available false: hết chỗ, đã quá giờ hoặc ngoài khoảng minDate–maxDate. */
public record SlotsDto(LocalDate date, LocalDate minDate, LocalDate maxDate, int maxItems, List<Slot> slots) {

    public record Slot(int hour, String label, int free, boolean available) {
    }
}
