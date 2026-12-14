package com.rentwear.rental;

import java.time.LocalDate;

/** Số bộ cho thuê được mà ngày đó chưa bị giữ lịch. */
public record DayFree(LocalDate date, int freeCount) {
}
