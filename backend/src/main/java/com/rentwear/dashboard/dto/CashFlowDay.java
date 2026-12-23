package com.rentwear.dashboard.dto;

import java.time.LocalDate;

/** Tiền thật vào/ra trong một ngày VN, gồm cả tiền cọc. */
public record CashFlowDay(LocalDate date, long in, long out) {
}
