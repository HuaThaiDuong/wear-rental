package com.rentwear.rental.order.dto;

import java.time.Instant;

/** Hủy bây giờ thì sao (contract 3.4, tính tại lúc gọi API). allowed = false thì 3 field còn lại null. */
public record CancellationDto(boolean allowed, Instant freeUntil, Long cancelFee, Long refundAmount) {

    public static final CancellationDto NOT_ALLOWED = new CancellationDto(false, null, null, null);
}
