package com.rentwear.dashboard.dto;

/** Tỉ lệ sử dụng kho: percent = bookedItemDays / availableItemDays, 1 chữ số thập phân. */
public record UtilizationDto(double percent, long bookedItemDays, long availableItemDays) {
}
